package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.domain.UserTokenType;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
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
    private final SessionRevocation sessionRevocation;
    private final Clock clock;

    EmailVerificationService(
            UserRepository users,
            EmailTokens emailTokens,
            IdentityMails mails,
            SessionRevocation sessionRevocation,
            Clock clock) {
        this.users = users;
        this.emailTokens = emailTokens;
        this.mails = mails;
        this.sessionRevocation = sessionRevocation;
        this.clock = clock;
    }

    /**
     * Consumes a verification token: the account becomes ACTIVE. Malformed, unknown, used and expired tokens all fail
     * with 400 AUTH_TOKEN_INVALID, and so does the token of a banned or deleted account.
     *
     * <p>Activating a pending account ends all its sessions: whoever registered may not be the address owner, and must
     * not keep a session in the account the owner has just claimed. The owner logs in again.
     */
    @Transactional
    public void verify(String rawToken) {
        UUID userId = emailTokens
                .consume(rawToken, UserTokenType.EMAIL_VERIFY)
                .orElseThrow(EmailVerificationService::invalidToken);
        User user = users.findById(userId)
                .filter(EmailVerificationService::isLive)
                .orElseThrow(EmailVerificationService::invalidToken);
        boolean wasPending = user.getStatus() == UserStatus.PENDING_VERIFICATION;
        user.verifyEmail(clock.instant());
        // The user row is already locked (consume); the token rows follow, as everywhere.
        int revoked = wasPending ? sessionRevocation.revokeAll(userId) : 0;
        log.info("E-mail verified: user {} ({} active tokens revoked)", userId, revoked);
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

    static boolean isLive(User user) {
        return user.getStatus() == UserStatus.ACTIVE || user.getStatus() == UserStatus.PENDING_VERIFICATION;
    }

    static DomainException invalidToken() {
        return new DomainException(ErrorCodes.AUTH_TOKEN_INVALID, HttpStatus.BAD_REQUEST);
    }

    private static DomainException alreadyVerified() {
        return new DomainException(ErrorCodes.AUTH_EMAIL_ALREADY_VERIFIED, HttpStatus.CONFLICT);
    }
}
