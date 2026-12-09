package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.EmailAddress;
import com.kovan.shop.identity.domain.OpaqueToken;
import com.kovan.shop.identity.domain.RefreshToken;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.RefreshTokenRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Login, refresh token rotation and logout (ADR-0003, spec §5 and §6.1). */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final SessionTokens sessionTokens;
    private final SessionRevocation sessionRevocation;
    private final PasswordVerifier passwordVerifier;
    private final LoginThrottle throttle;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            SessionTokens sessionTokens,
            SessionRevocation sessionRevocation,
            PasswordVerifier passwordVerifier,
            LoginThrottle throttle,
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.sessionTokens = sessionTokens;
        this.sessionRevocation = sessionRevocation;
        this.passwordVerifier = passwordVerifier;
        this.throttle = throttle;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Starts a new session (a new refresh token family). Unknown e-mail and wrong password fail identically with 401
     * AUTH_INVALID_CREDENTIALS and are counted per e-mail; a locked e-mail fails with 429 AUTH_TOO_MANY_ATTEMPTS before
     * any password check, registered or not ({@link LoginThrottle}). A banned account fails with 403
     * AUTH_ACCOUNT_DISABLED only after the right password. Unverified accounts may log in.
     *
     * <p>Not one transaction: the password check (bcrypt) runs without holding a connection, a failure is counted in a
     * transaction of its own, and only a successful login opens the transaction that starts the session.
     */
    public IssuedTokens login(String email, String password, ClientInfo client) {
        String normalized = EmailAddress.normalize(email);
        Optional<User> account = users.findWithRolesByEmail(normalized)
                // Deleted accounts have an anonymised e-mail and cannot match; this is a second line of defence.
                .filter(user -> user.getStatus() != UserStatus.DELETED);

        if (account.isEmpty()) {
            throttle.checkNotLocked(normalized);
            passwordVerifier.spendCheck(password);
            log.info("Login failed: unknown account");
            throttle.recordFailure(normalized);
            throw invalidCredentials();
        }
        User user = account.get();
        throttle.checkNotLocked(user);
        if (!passwordVerifier.matches(password, user.getPasswordHash())) {
            log.info("Login failed: wrong password for user {}", user.getId());
            throttle.recordFailure(user.getId());
            throw invalidCredentials();
        }
        // The ban is checked in startSession, after the lock: a locked account answers 429 whatever its status.
        return transaction.execute(status -> startSession(user.getId(), user.getPasswordHash(), client));
    }

    /** The successful login, after the password matched {@code verifiedHash}. */
    private IssuedTokens startSession(UUID userId, String verifiedHash, ClientInfo client) {
        // Serialises with logout everywhere, password reset and failed-login counting, so a revocation cannot miss this
        // session and a lock set meanwhile is seen.
        users.lockById(userId);
        // The checks so far used the row as it was before the lock. A password reset, ban or lock may have committed
        // while this request waited; with the lock held, read the committed row again.
        User current = users.findWithRolesById(userId).orElseThrow(AuthService::invalidCredentials);
        if (!current.getPasswordHash().equals(verifiedHash) || current.getStatus() == UserStatus.DELETED) {
            log.info("Login refused: credentials of user {} changed during the login", userId);
            throw invalidCredentials();
        }
        throttle.checkNotLocked(current);
        if (current.getStatus() == UserStatus.BANNED) {
            log.info("Login refused: user {} is banned", userId);
            throw new DomainException(ErrorCodes.AUTH_ACCOUNT_DISABLED, HttpStatus.FORBIDDEN);
        }
        current.clearFailedLogins();
        SessionTokens.Issued issued = sessionTokens.startSession(current, client);
        log.info(
                "Login succeeded: user {}, session {}",
                userId,
                issued.refreshToken().getFamilyId());
        return issued.tokens();
    }

    /**
     * Rotates a refresh token. Empty means 401 AUTH_REFRESH_INVALID. Revocations made on the way (reuse of a revoked
     * token, an ended session, an account that may no longer hold sessions) are committed even then, which is why this
     * returns rather than throws.
     *
     * <p>Locking: the owner's user row first (see {@link UserRepository#lockById}), then the token row. Every session
     * mutation takes the user lock, so concurrent rotations, logouts and revocations of one user run one after the
     * other and each sees the tokens the previous one committed.
     */
    @Transactional
    public Optional<IssuedTokens> refresh(String rawToken, ClientInfo client) {
        if (!OpaqueToken.isWellFormed(rawToken)) {
            return Optional.empty();
        }
        String hash = OpaqueToken.hash(rawToken);
        Optional<UUID> owner = refreshTokens.findUserIdByTokenHash(hash);
        if (owner.isEmpty() || users.lockById(owner.get()).isEmpty()) {
            return Optional.empty();
        }
        Optional<RefreshToken> found = refreshTokens.findByTokenHashForUpdate(hash);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        RefreshToken token = found.get();
        Instant now = clock.instant();
        if (token.isRevoked()) {
            // A token is presented again after rotation or logout: treat the session as stolen (ADR-0003).
            int revoked = refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.warn(
                    "Revoked refresh token reused: user {}, session {} closed ({} active tokens revoked)",
                    token.getUserId(),
                    token.getFamilyId(),
                    revoked);
            return Optional.empty();
        }
        if (!now.isBefore(sessionTokens.sessionEnd(token))) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.info(
                    "Refresh refused: session {} of user {} reached its maximum age",
                    token.getFamilyId(),
                    token.getUserId());
            return Optional.empty();
        }
        if (token.isExpired(now)) {
            return Optional.empty();
        }
        Optional<User> user = users.findWithRolesById(token.getUserId()).filter(User::isLive);
        if (user.isEmpty()) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.info("Refresh refused: user {} may not hold sessions", token.getUserId());
            return Optional.empty();
        }
        SessionTokens.Issued issued = sessionTokens.continueSession(user.get(), token, client);
        token.rotate(issued.refreshToken(), now);
        return Optional.of(issued.tokens());
    }

    /** Ends the session of the given refresh token, if it is one. Unknown tokens are ignored. */
    @Transactional
    public void logout(String rawToken) {
        if (!OpaqueToken.isWellFormed(rawToken)) {
            return;
        }
        String hash = OpaqueToken.hash(rawToken);
        refreshTokens
                .findUserIdByTokenHash(hash)
                .flatMap(users::lockById)
                .ifPresent(userId -> refreshTokens
                        .findByTokenHash(hash)
                        .ifPresent(token -> refreshTokens.revokeFamily(token.getFamilyId(), clock.instant())));
    }

    /** Ends every session of the user. Access tokens stay valid until they expire (at most 15 minutes). */
    @Transactional
    public void logoutEverywhere(UUID userId) {
        int revoked = sessionRevocation.revokeAll(userId);
        log.info("Logout everywhere: user {} ({} active tokens revoked)", userId, revoked);
    }

    private static DomainException invalidCredentials() {
        return new DomainException(ErrorCodes.AUTH_INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED);
    }
}
