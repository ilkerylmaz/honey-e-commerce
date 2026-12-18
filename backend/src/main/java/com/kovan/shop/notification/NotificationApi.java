package com.kovan.shop.notification;

import java.time.Duration;

/**
 * Transactional e-mails (spec §8, ADR-0010). Every method but those about orders returns at once: the mail is rendered
 * and sent on Spring Boot's {@code applicationTaskExecutor}. A failure is logged (recipient masked) and not reported to
 * the caller, so the caller's response neither waits for nor depends on SMTP. Callers invoke these after their
 * transaction has committed.
 *
 * <p>The mails about orders are sent on the caller's thread, and a failure is reported, so that the caller can try again
 * later. Do not call them inside a transaction: they wait for SMTP.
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
     * "We have received your order", after it was paid.
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderConfirmation(MailRecipient recipient, OrderConfirmation order);

    /**
     * "Your order is on its way", with the carrier and the tracking number if they are known.
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderShipped(MailRecipient recipient, OrderProgress order);

    /**
     * "Your order was delivered".
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderDelivered(MailRecipient recipient, OrderProgress order);

    /**
     * "Your order was cancelled", and its money is on its way back.
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderCancelled(MailRecipient recipient, OrderRefund order);

    /**
     * "Your order was refunded", after it had been delivered.
     *
     * @throws MailNotSentException if the mail server did not take the mail
     */
    void sendOrderRefunded(MailRecipient recipient, OrderRefund order);
}
