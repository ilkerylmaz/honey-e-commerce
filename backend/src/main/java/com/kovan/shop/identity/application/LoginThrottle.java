package com.kovan.shop.identity.application;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.Ticker;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.RetryAfter;
import com.kovan.shop.identity.domain.FailedLogins;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Failed logins per e-mail and the lockout (spec §6.1, acceptance criteria 10 and 10a). Registered accounts keep their
 * count in the users row; unknown e-mails in a bounded in-memory cache keyed by the normalised address. Both follow
 * {@link FailedLogins}, and a locked e-mail gets exactly the same 429 AUTH_TOO_MANY_ATTEMPTS with {@code Retry-After}
 * either way, so the lockout does not tell whether an address is registered.
 *
 * <p>Known limit (accepted): a failure on a registered account writes one row, on an unknown e-mail only memory. bcrypt
 * dominates either request, and the login rate limit bounds the attempts. A restart forgets the in-memory counters while
 * the database locks stay.
 */
@Component
public class LoginThrottle {

    /** Unknown e-mails tracked at once; when full, the least valuable entries are dropped first. */
    static final long MAX_UNKNOWN_EMAILS = 100_000;

    private static final long EVICTION_WARNING_INTERVAL_MILLIS = 60_000;

    private static final Logger log = LoggerFactory.getLogger(LoginThrottle.class);

    private final UserRepository users;
    private final IdentityMails mails;
    private final TransactionTemplate ownTransaction;
    private final Clock clock;
    private final int maxAttempts;
    private final Duration lockDuration;
    private final Duration notifyInterval;
    private final Cache<String, FailedLogins> unknownEmails;
    private final AtomicLong lastEvictionWarning = new AtomicLong(Long.MIN_VALUE / 2);

    LoginThrottle(
            UserRepository users,
            IdentityMails mails,
            PlatformTransactionManager transactionManager,
            IdentityProperties properties,
            Clock clock) {
        this.users = users;
        this.mails = mails;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.maxAttempts = properties.lockout().maxAttempts();
        this.lockDuration = properties.lockout().duration();
        this.notifyInterval = properties.lockout().notifyInterval();
        // An entry is worthless once the window after its last failure (or its lock) is over, which is exactly
        // lockDuration after its last write. The ticker follows the application clock, so tests can move time.
        this.unknownEmails = Caffeine.newBuilder()
                .maximumSize(MAX_UNKNOWN_EMAILS)
                .expireAfterWrite(lockDuration)
                .ticker(clockTicker(clock))
                .removalListener((String email, FailedLogins failures, RemovalCause cause) -> {
                    if (cause == RemovalCause.SIZE) {
                        warnEviction();
                    }
                })
                .build();
    }

    /** Fails with 429 AUTH_TOO_MANY_ATTEMPTS if the account is locked. Call before checking the password. */
    void checkNotLocked(User user) {
        Instant now = clock.instant();
        if (user.isLocked(now)) {
            log.info("Login refused: user {} is locked", user.getId());
            throw tooManyAttempts(user.getLockedUntil(), now);
        }
    }

    /** The same for an e-mail without an account; {@code email} is normalised. */
    void checkNotLocked(String email) {
        Instant now = clock.instant();
        FailedLogins failures = unknownEmails.getIfPresent(email);
        if (failures != null && failures.isLocked(now)) {
            log.info("Login refused: unknown account is locked");
            throw tooManyAttempts(failures.lockedUntil(), now);
        }
    }

    /**
     * Counts a wrong password, in a transaction of its own: the login fails afterwards, and nothing it does may undo the
     * count. The user row is locked first, so concurrent failures are counted one after the other (no lost update, no
     * optimistic lock failure) and only one of them starts the lock. The owner is mailed after commit, unless the
     * account is banned (as with forgot-password) or was mailed about a lock within the notify interval (24 hours), so
     * that an attacker who keeps the account locked cannot flood the inbox.
     *
     * @throws DomainException 429 AUTH_TOO_MANY_ATTEMPTS if a concurrent failure locked the account meanwhile;
     *     otherwise the caller answers 401
     */
    void recordFailure(UUID userId) {
        Instant now = clock.instant();
        Optional<Instant> lockedBefore = ownTransaction.execute(status -> {
            if (users.lockById(userId).isEmpty()) {
                return Optional.<Instant>empty();
            }
            User user = users.findById(userId).orElseThrow();
            if (user.isLocked(now)) {
                return Optional.of(user.getLockedUntil());
            }
            if (user.getStatus() == UserStatus.DELETED) {
                return Optional.<Instant>empty();
            }
            if (user.registerFailedLogin(now, maxAttempts, lockDuration)) {
                log.warn("Account locked after {} failed logins: user {}", maxAttempts, user.getId());
                if (user.getStatus() == UserStatus.BANNED) {
                    log.info("Lock mail not sent: user {} is banned", user.getId());
                } else if (user.claimLockNotification(now, notifyInterval)) {
                    mails.accountLocked(user, lockDuration);
                } else {
                    log.info("Lock mail not sent: user {} was notified within {}", user.getId(), notifyInterval);
                }
            }
            return Optional.<Instant>empty();
        });
        if (lockedBefore != null && lockedBefore.isPresent()) {
            throw tooManyAttempts(lockedBefore.get(), now);
        }
    }

    /** The same for an e-mail without an account; {@code email} is normalised. No mail: there is no one to tell. */
    void recordFailure(String email) {
        Instant now = clock.instant();
        boolean[] lockedBefore = {false};
        FailedLogins result = unknownEmails.asMap().compute(email, (key, current) -> {
            FailedLogins failures = current == null ? FailedLogins.NONE : current;
            if (failures.isLocked(now)) {
                lockedBefore[0] = true;
                return failures;
            }
            return failures.register(now, maxAttempts, lockDuration);
        });
        if (lockedBefore[0]) {
            throw tooManyAttempts(result.lockedUntil(), now);
        }
        if (result.isLocked(now)) {
            log.warn("Unknown account locked after {} failed logins", maxAttempts);
        }
    }

    /**
     * Many distinct unknown e-mails: counters are dropped before their window ends, so their lock no longer holds. Logged
     * at most once a minute (an attack evicts many), without the address.
     */
    private void warnEviction() {
        long nowMillis = System.currentTimeMillis();
        long last = lastEvictionWarning.get();
        if (nowMillis - last >= EVICTION_WARNING_INTERVAL_MILLIS
                && lastEvictionWarning.compareAndSet(last, nowMillis)) {
            log.warn("Failed-login counters of unknown e-mails evicted: more than {} tracked", MAX_UNKNOWN_EMAILS);
        }
    }

    /** Forgets the in-memory counters of unknown e-mails. For tests, which share one application context. */
    public void reset() {
        unknownEmails.invalidateAll();
    }

    /** Identical for registered and unknown e-mails: same status, body and {@code Retry-After}. */
    private static DomainException tooManyAttempts(Instant lockedUntil, Instant now) {
        return new DomainException(
                ErrorCodes.AUTH_TOO_MANY_ATTEMPTS,
                HttpStatus.TOO_MANY_REQUESTS,
                RetryAfter.headers(Duration.between(now, lockedUntil)));
    }

    /** Nanoseconds since the epoch on the application clock. */
    private static Ticker clockTicker(Clock clock) {
        return () -> {
            Instant now = clock.instant();
            return Math.addExact(Math.multiplyExact(now.getEpochSecond(), 1_000_000_000L), now.getNano());
        };
    }
}
