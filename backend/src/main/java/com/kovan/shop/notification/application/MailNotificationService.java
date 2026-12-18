package com.kovan.shop.notification.application;

import com.kovan.shop.notification.MailNotSentException;
import com.kovan.shop.notification.MailRecipient;
import com.kovan.shop.notification.NotificationApi;
import com.kovan.shop.notification.OrderConfirmation;
import com.kovan.shop.notification.OrderProgress;
import com.kovan.shop.notification.OrderRefund;
import com.kovan.shop.notification.infrastructure.ComposedMail;
import com.kovan.shop.notification.infrastructure.MailComposer;
import com.kovan.shop.notification.infrastructure.MailSettings;
import com.kovan.shop.notification.infrastructure.MailTemplate;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends the mails of {@link NotificationApi} over SMTP, each on Spring Boot's {@code applicationTaskExecutor} except
 * those about orders, which are sent on the caller's thread.
 *
 * <p>Logs carry the masked recipient and, on failure, only the exception types: SMTP error messages often quote the
 * address, and the mail body holds secret links.
 */
@Service
class MailNotificationService implements NotificationApi {

    /** The bean name of Spring Boot's auto-configured executor. */
    static final String EXECUTOR = "applicationTaskExecutor";

    private static final Logger log = LoggerFactory.getLogger(MailNotificationService.class);

    private final JavaMailSender sender;
    private final MailComposer composer;
    private final MailSettings settings;

    MailNotificationService(JavaMailSender sender, MailComposer composer, MailSettings settings) {
        this.sender = sender;
        this.composer = composer;
        this.settings = settings;
    }

    @Async(EXECUTOR)
    @Override
    public void sendEmailVerification(MailRecipient recipient, String link, Duration validity) {
        send(MailTemplate.EMAIL_VERIFICATION, recipient, Map.of("link", link, "validity", composer.describe(validity)));
    }

    @Async(EXECUTOR)
    @Override
    public void sendExistingAccountNotice(MailRecipient recipient, String loginLink, String resetLink) {
        send(MailTemplate.EXISTING_ACCOUNT, recipient, Map.of("loginLink", loginLink, "resetLink", resetLink));
    }

    @Async(EXECUTOR)
    @Override
    public void sendPasswordReset(MailRecipient recipient, String link, Duration validity) {
        send(MailTemplate.PASSWORD_RESET, recipient, Map.of("link", link, "validity", composer.describe(validity)));
    }

    @Async(EXECUTOR)
    @Override
    public void sendPasswordChanged(MailRecipient recipient) {
        send(MailTemplate.PASSWORD_CHANGED, recipient, Map.of());
    }

    @Async(EXECUTOR)
    @Override
    public void sendAccountLocked(MailRecipient recipient, Duration lockDuration, String resetLink) {
        send(
                MailTemplate.ACCOUNT_LOCKED,
                recipient,
                Map.of("lockDuration", composer.describe(lockDuration), "resetLink", resetLink));
    }

    @Override
    public void sendOrderConfirmation(MailRecipient recipient, OrderConfirmation order) {
        sendNow(
                MailTemplate.ORDER_CONFIRMATION,
                recipient,
                () -> composer.composeOrderConfirmation(recipient.firstName(), order));
    }

    @Override
    public void sendOrderShipped(MailRecipient recipient, OrderProgress order) {
        sendProgress(MailTemplate.ORDER_SHIPPED, recipient, order);
    }

    @Override
    public void sendOrderDelivered(MailRecipient recipient, OrderProgress order) {
        sendProgress(MailTemplate.ORDER_DELIVERED, recipient, order);
    }

    @Override
    public void sendOrderCancelled(MailRecipient recipient, OrderRefund order) {
        sendRefund(MailTemplate.ORDER_CANCELLED, recipient, order);
    }

    @Override
    public void sendOrderRefunded(MailRecipient recipient, OrderRefund order) {
        sendRefund(MailTemplate.ORDER_REFUNDED, recipient, order);
    }

    private void sendRefund(MailTemplate template, MailRecipient recipient, OrderRefund order) {
        sendNow(template, recipient, () -> composer.composeOrderRefund(template, recipient.firstName(), order));
    }

    private void sendProgress(MailTemplate template, MailRecipient recipient, OrderProgress order) {
        sendNow(template, recipient, () -> composer.composeOrderProgress(template, recipient.firstName(), order));
    }

    private void sendNow(MailTemplate template, MailRecipient recipient, Supplier<ComposedMail> mail) {
        try {
            deliver(template, recipient, mail.get());
        } catch (MessagingException | RuntimeException ex) {
            throw new MailNotSentException("Mail " + template + " not sent: " + causes(ex));
        }
    }

    /** Never throws: the caller's request has already succeeded; the user can ask again. */
    private void send(MailTemplate template, MailRecipient recipient, Map<String, Object> variables) {
        try {
            deliver(template, recipient, composer.compose(template, recipient.firstName(), variables));
        } catch (MessagingException | RuntimeException ex) {
            log.warn("Mail {} to {} could not be sent: {}", template, recipient, causes(ex));
        }
    }

    private void deliver(MailTemplate template, MailRecipient recipient, ComposedMail mail) throws MessagingException {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(settings.from());
        helper.setTo(recipient.email());
        helper.setSubject(mail.subject());
        helper.setText(mail.text(), mail.html());
        sender.send(message);
        log.info("Mail {} sent to {}", template, recipient);
    }

    /** Exception types along the cause chain, without their messages. */
    private static String causes(Throwable ex) {
        StringJoiner joiner = new StringJoiner(" <- ");
        for (Throwable cause = ex; cause != null && joiner.length() < 500; cause = cause.getCause()) {
            joiner.add(cause.getClass().getName());
        }
        return joiner.toString();
    }
}
