package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserToken;
import com.kovan.shop.identity.domain.UserTokenType;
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

/** E-mail verification link and its resending (spec §6.1, acceptance criteria 5–7). */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final UserRepository users;
    private final EmailTokens emailTokens;
    private final IdentityMails mails;
    private final PasswordVerifier passwordVerifier;
    private final Clock clock;

    EmailVerificationService(
            UserRepository users,
            EmailTokens emailTokens,
            IdentityMails mails,
            PasswordVerifier passwordVerifier,
            Clock clock) {
        this.users = users;
        this.emailTokens = emailTokens;
        this.mails = mails;
        this.passwordVerifier = passwordVerifier;
        this.clock = clock;
    }

    /**
     * Verifies the address with the link's token and the account's password; the account becomes ACTIVE. The password
     * proves that whoever opens the link also chose the account's password: a registration with someone else's address
     * cannot be claimed by the registrant (no inbox access) nor activated by the owner with the registrant's password
     * still in place (the owner resets it first, spec §6.1).
     *
     * <p>Malformed, unknown, used and expired tokens, the token of a banned or deleted account and a wrong password all
     * fail with the same 400 AUTH_TOKEN_INVALID, and every path does one bcrypt check. A wrong password leaves the token
     * usable.
     */
    @Transactional
    public void verify(String rawToken, String password) {
        Optional<UserToken> token = emailTokens.lockUsable(rawToken, UserTokenType.EMAIL_VERIFY);
        Optional<User> account =
                token.flatMap(t -> users.findById(t.getUserId())).filter(User::isLive);
        if (account.isEmpty()) {
            passwordVerifier.spendCheck(password);
            throw EmailTokens.invalidToken();
        }
        User user = account.get();
        if (!passwordVerifier.matches(password, user.getPasswordHash())) {
            log.info("E-mail verification refused: wrong password for user {}", user.getId());
            throw EmailTokens.invalidToken();
        }
        Instant now = clock.instant();
        token.get().markUsed(now);
        user.verifyEmail(now);
        log.info("E-mail verified: user {}", user.getId());
    }

    /**
     * Sends a new verification link; earlier unused links stop working. 409 AUTH_EMAIL_ALREADY_VERIFIED if there is
     * nothing to verify. An access token may outlive its account for up to 15 minutes: a deleted account gets 401
     * AUTH_UNAUTHENTICATED, a banned one 403 AUTH_ACCOUNT_DISABLED.
     */
    @Transactional
    public void resend(UUID userId) {
        // Serialises concurrent resends, so only the newest link stays valid.
        if (users.lockById(userId).isEmpty()) {
            throw new DomainException(ErrorCodes.AUTH_UNAUTHENTICATED, HttpStatus.UNAUTHORIZED);
        }
        User user = users.findById(userId).orElseThrow();
        switch (user.getStatus()) {
            case DELETED -> throw new DomainException(ErrorCodes.AUTH_UNAUTHENTICATED, HttpStatus.UNAUTHORIZED);
            case BANNED -> throw new DomainException(ErrorCodes.AUTH_ACCOUNT_DISABLED, HttpStatus.FORBIDDEN);
            case ACTIVE -> throw alreadyVerified();
            case PENDING_VERIFICATION -> {
                if (user.isEmailVerified()) {
                    throw alreadyVerified();
                }
            }
        }
        mails.emailVerification(user, emailTokens.issue(userId, UserTokenType.EMAIL_VERIFY));
        log.info("Verification mail requested again: user {}", userId);
    }

    private static DomainException alreadyVerified() {
        return new DomainException(ErrorCodes.AUTH_EMAIL_ALREADY_VERIFIED, HttpStatus.CONFLICT);
    }
}
