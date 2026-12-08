package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.identity.domain.EmailAddress;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserTokenType;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** forgot-password and reset-password (spec §6.1 "Şifre sıfırlama", acceptance criteria 19–20). */
@Service
public class PasswordResetService {

    /** The request field of the new password, for validation errors raised here. */
    public static final String NEW_PASSWORD_FIELD = "newPassword";

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository users;
    private final EmailTokens emailTokens;
    private final IdentityMails mails;
    private final SessionRevocation sessionRevocation;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    PasswordResetService(
            UserRepository users,
            EmailTokens emailTokens,
            IdentityMails mails,
            SessionRevocation sessionRevocation,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.users = users;
        this.emailTokens = emailTokens;
        this.mails = mails;
        this.sessionRevocation = sessionRevocation;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /**
     * Mails a reset link to an ACTIVE or PENDING_VERIFICATION account; unknown, banned and deleted addresses get nothing.
     * The caller answers 202 either way, and the mail goes out after commit and asynchronously, so the response does
     * not depend on SMTP. The eligible path still does a little more database work (lock, invalidate, insert).
     */
    @Transactional
    public void requestReset(String email) {
        Optional<User> account =
                users.findByEmail(EmailAddress.normalize(email)).filter(User::isLive);
        if (account.isEmpty()) {
            log.info("Password reset requested for an unknown or ineligible account");
            return;
        }
        User user = account.get();
        // Serialises concurrent requests, so only the newest link stays valid.
        users.lockById(user.getId());
        mails.passwordReset(user, emailTokens.issue(user.getId(), UserTokenType.PASSWORD_RESET));
        log.info("Password reset requested: user {}", user.getId());
    }

    /**
     * Sets a new password with a reset token. Ends every session (lock order: user row, then tokens), lifts a lockout
     * and mails "your password was changed". The status and the verification are left alone: a pending account stays
     * pending, so its name (chosen by whoever registered) is not used in mails, and the owner verifies afterwards with a
     * new link and the new password (spec §6.1). An invalid token fails with 400 AUTH_TOKEN_INVALID; a password equal to
     * the account's e-mail with 400 VALIDATION_FAILED, and then the token stays usable.
     */
    @Transactional
    public void reset(String rawToken, String newPassword) {
        UUID userId =
                emailTokens.consume(rawToken, UserTokenType.PASSWORD_RESET).orElseThrow(EmailTokens::invalidToken);
        User user = users.findById(userId).filter(User::isLive).orElseThrow(EmailTokens::invalidToken);
        // The request has no e-mail, so the "not the e-mail itself" rule is checked here.
        passwordPolicy.check(newPassword, user.getEmail()).ifPresent(code -> {
            throw new FieldValidationException(NEW_PASSWORD_FIELD, code);
        });
        Instant now = clock.instant();
        user.changePassword(passwordEncoder.encode(newPassword), now);
        user.clearLock();
        mails.passwordChanged(user);
        // Last: flushes the changes above, then detaches the user (bulk update).
        int revoked = sessionRevocation.revokeAll(userId);
        log.info("Password reset: user {} ({} active tokens revoked)", userId, revoked);
    }
}
