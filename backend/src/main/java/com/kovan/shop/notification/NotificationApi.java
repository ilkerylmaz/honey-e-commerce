package com.kovan.shop.notification;

import java.time.Duration;

/**
 * Transactional e-mails (spec §8, ADR-0010). Every method but {@link #sendOrderConfirmation} returns at once: the mail
 * is rendered and sent on Spring Boot's {@code applicationTaskExecutor}. A failure is logged (recipient masked) and not
 * reported to the caller, so the caller's response neither waits for nor depends on SMTP. Callers invoke these after
 * their transaction has committed.
 *
 * <p>Links carry single-use secrets. They exist only in the mail; this module never logs or stores them.
 */
public interface NotificationApi {

    /** "Verify your e-mail address" with the verification link, valid for {@code validity}. */
    void sendEmailVerification(MailRecipient recipient, String link, Duration validity);

    /** "You already have an account" after a registration attempt with the recipient's address. */
    void sendExistingAccountNotice(MailRecipient recipient, String loginLink, String resetLink);

    /** "Reset your password" with the reset link, valid for {@code validity}. */
    void sendPasswordReset(MailRecipient recipient, String link, Duration validity);

    /** "Your password was changed". */
    void sendPasswordChanged(MailRecipient recipient);

    /**
     * "Your account is locked for {@code lockDuration}" after too many failed logins, with a link to choose a new
     * password ({@code resetLink}, the "forgot password" page) in case it was not the owner.
     */
    void sendAccountLocked(MailRecipient recipient, Duration lockDuration, String resetLink);

    /**
     * "We have received your order", after it was paid. Sends on the caller's thread and reports a failure, so that the
     * caller can try again later. Do not call it inside a transaction: it waits for SMTP.
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderConfirmation(MailRecipient recipient, OrderConfirmation order);
}
