package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.identity.application.PasswordResetService;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Mails are sent after commit on the task executor: no response waits for SMTP, whichever branch of a flow sends the
 * mail, and an SMTP failure is logged (recipient masked) without failing the request.
 */
@ExtendWith(OutputCaptureExtension.class)
class MailDispatchTest extends AuthApiTest {

    @Autowired
    private PasswordResetService passwordReset;

    @Autowired
    private TransactionTemplate transaction;

    /**
     * A mail is handed over only after commit. The reset below runs completely, including registering the "password
     * changed" mail, but the surrounding transaction then fails: no mail, no new password, the link still works.
     */
    @Test
    void rolledBackTransactionSendsNoMail() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);

        try {
            transaction.executeWithoutResult(status -> {
                passwordReset.reset(token, "Yeni-Petek-Şifresi-7");
                throw new IllegalStateException("fails after the mail was registered");
            });
        } catch (IllegalStateException expected) {
            // The rollback is the point of the test.
        }

        assertThat(mailsTo(email)).noneMatch(mail -> mail.subject().equals(CHANGED_SUBJECT));
        assertThat(login(email, PASSWORD)).hasStatusOk();
        assertThat(resetPassword(token, "Yeni-Petek-Şifresi-7")).hasStatus(204);
        assertThat(lastMailTo(email, CHANGED_SUBJECT)).isNotNull();
    }

    /** Both registration branches and the eligible forgot-password branch answer while SMTP hangs. */
    @Test
    void responsesDoNotWaitForSmtp() {
        String email = uniqueEmail();
        registeredUser(email);
        String other = uniqueEmail();
        int before = mailsTo(email).size();
        CountDownLatch smtp = mails.block();
        try {
            assertThat(register(other, PASSWORD)).hasStatus(202); // new address: verification mail
            assertThat(register(email, PASSWORD)).hasStatus(202); // existing address: notice
            assertThat(forgotPassword(email)).hasStatus(202);
            assertThat(mails.sentTo(email)).hasSize(before);
            assertThat(mails.sentTo(other)).isEmpty();
        } finally {
            smtp.countDown();
        }
        assertThat(mailsTo(email)).hasSize(before + 2);
        assertThat(mailsTo(other)).hasSize(1);
    }

    @Test
    void smtpFailureIsLoggedMaskedAndTheRequestStillSucceeds(CapturedOutput output) {
        String email = uniqueEmail();
        // SMTP errors often quote the address; it must not reach the log.
        mails.failWith(new MailSendException("550 5.1.1 <" + email + ">: Recipient address rejected"));

        assertThat(register(email, PASSWORD)).hasStatus(202);

        assertThat(mailsTo(email)).isEmpty();
        String masked = "u***@example.com";
        assertThat(output.getAll())
                .contains("Mail EMAIL_VERIFICATION to MailRecipient[" + masked + "] could not be sent: "
                        + MailSendException.class.getName())
                .doesNotContain(email)
                .doesNotContain("Recipient address rejected");
        // The account exists; the user can ask for the mail again.
        mails.reset();
        assertThat(userStatus(userId(email))).isEqualTo("PENDING_VERIFICATION");
    }
}
