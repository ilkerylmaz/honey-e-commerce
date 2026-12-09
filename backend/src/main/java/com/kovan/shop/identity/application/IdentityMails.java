package com.kovan.shop.identity.application;

import com.kovan.shop.common.infrastructure.web.FrontendProperties;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.domain.UserTokenType;
import com.kovan.shop.notification.MailRecipient;
import com.kovan.shop.notification.NotificationApi;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The identity mails (spec §8). Every mail is handed to {@link NotificationApi} after the current transaction has
 * committed, never before (a rolled-back registration sends nothing) and never synchronously: NotificationApi sends on
 * an executor, so no response waits for SMTP, and every branch of a flow (new or existing e-mail, eligible or not)
 * dispatches the same way.
 *
 * <p>Raw tokens only live in the links passed on here. If the application stops between commit and sending, the mail is
 * lost; the user asks again (accepted, spec §8).
 */
@Component
class IdentityMails {

    static final String VERIFY_EMAIL_PAGE = "/eposta-dogrula";
    static final String RESET_PASSWORD_PAGE = "/sifre-sifirla";
    static final String LOGIN_PAGE = "/giris";
    static final String FORGOT_PASSWORD_PAGE = "/sifremi-unuttum";

    private static final Logger log = LoggerFactory.getLogger(IdentityMails.class);

    private final NotificationApi notifications;
    private final FrontendProperties frontend;
    private final EmailTokens tokens;

    IdentityMails(NotificationApi notifications, FrontendProperties frontend, EmailTokens tokens) {
        this.notifications = notifications;
        this.frontend = frontend;
        this.tokens = tokens;
    }

    void emailVerification(User user, String rawToken) {
        MailRecipient recipient = recipient(user);
        String link = tokenLink(VERIFY_EMAIL_PAGE, rawToken);
        Duration validity = tokens.validity(UserTokenType.EMAIL_VERIFY);
        afterCommit(
                "email verification",
                user.getId(),
                () -> notifications.sendEmailVerification(recipient, link, validity));
    }

    void existingAccount(User user) {
        MailRecipient recipient = recipient(user);
        String loginLink = frontend.link(LOGIN_PAGE).build().toUriString();
        String resetLink = frontend.link(FORGOT_PASSWORD_PAGE).build().toUriString();
        afterCommit(
                "existing account",
                user.getId(),
                () -> notifications.sendExistingAccountNotice(recipient, loginLink, resetLink));
    }

    void passwordReset(User user, String rawToken) {
        MailRecipient recipient = recipient(user);
        String link = tokenLink(RESET_PASSWORD_PAGE, rawToken);
        Duration validity = tokens.validity(UserTokenType.PASSWORD_RESET);
        afterCommit("password reset", user.getId(), () -> notifications.sendPasswordReset(recipient, link, validity));
    }

    void passwordChanged(User user) {
        MailRecipient recipient = recipient(user);
        afterCommit("password changed", user.getId(), () -> notifications.sendPasswordChanged(recipient));
    }

    /** "Your account is locked" with a link to the "forgot password" page (spec §6.1). */
    void accountLocked(User user, Duration lockDuration) {
        MailRecipient recipient = recipient(user);
        String resetLink = frontend.link(FORGOT_PASSWORD_PAGE).build().toUriString();
        afterCommit(
                "account locked",
                user.getId(),
                () -> notifications.sendAccountLocked(recipient, lockDuration, resetLink));
    }

    /**
     * The stored name is used only once the address is verified. Before that, whoever registered chose the name, and
     * that may not be the address owner (a registration with someone else's address): such text must not reach the
     * owner in a genuine mail. The verification mail therefore always greets without a name.
     */
    private static MailRecipient recipient(User user) {
        // Every flow filters deleted accounts out before; their e-mail column is no address any more.
        if (user.getStatus() == UserStatus.DELETED) {
            throw new IllegalStateException("No mails to deleted accounts");
        }
        return new MailRecipient(user.getEmail(), user.isEmailVerified() ? user.getFirstName() : null);
    }

    /** The token is base64url, so it needs no encoding in the query. */
    private String tokenLink(String page, String rawToken) {
        return frontend.link(page).queryParam("token", rawToken).build().toUriString();
    }

    private static void afterCommit(String mail, UUID userId, Runnable dispatch) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Mails are dispatched after commit; call inside a transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    dispatch.run();
                } catch (RuntimeException ex) {
                    // For example a rejected task during shutdown. The transaction has committed; do not fail the
                    // response. No exception message: it could quote the recipient.
                    log.error(
                            "Could not dispatch the {} mail for user {}: {}",
                            mail,
                            userId,
                            ex.getClass().getName());
                }
            }
        });
    }
}
