package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.identity.application.EmailVerificationService;
import com.kovan.shop.identity.application.PasswordResetService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A link is single-use even when it is opened twice at the same time. The first use is held open in its own transaction
 * after it consumed the token; the second runs meanwhile, must wait for the locks, and then finds the token used.
 */
class EmailTokenConcurrencyTest extends AuthApiTest {

    private static final long WAIT_SECONDS = 20;

    @Autowired
    private EmailVerificationService emailVerification;

    @Autowired
    private PasswordResetService passwordReset;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void concurrentVerificationsWithOneLinkSucceedOnce() throws Exception {
        String email = uniqueEmail();
        registeredUser(email);
        String token = verificationToken(email);

        CountDownLatch release = holdOpen(() -> emailVerification.verify(token, PASSWORD));
        Future<?> second = pool.submit(() -> emailVerification.verify(token, PASSWORD));

        assertBlocked(second);
        release.countDown();
        assertInvalidToken(second);
    }

    @Test
    void concurrentResetsWithOneLinkSucceedOnce() throws Exception {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);

        CountDownLatch release = holdOpen(() -> passwordReset.reset(token, "Birinci-Yeni-Şifre-1"));
        Future<?> second = pool.submit(() -> passwordReset.reset(token, "İkinci-Yeni-Şifre-2"));

        assertBlocked(second);
        release.countDown();
        assertInvalidToken(second);
        asyncTasks.awaitIdle();
        assertThat(login(email, "Birinci-Yeni-Şifre-1")).hasStatusOk();
    }

    /**
     * A wrong password waits for a verification in flight like any other attempt, then finds the token used (one answer
     * for both).
     */
    @Test
    void wrongPasswordDuringAVerificationIsAnInvalidToken() throws Exception {
        String email = uniqueEmail();
        registeredUser(email);
        String token = verificationToken(email);

        CountDownLatch release = holdOpen(() -> emailVerification.verify(token, PASSWORD));
        Future<?> second = pool.submit(() -> emailVerification.verify(token, "Wrong-Password-123"));

        assertBlocked(second);
        release.countDown();
        assertInvalidToken(second);
    }

    /**
     * Issuing and consuming for one user serialise on the user row (same lock order, no deadlock): a resend that waits
     * for a verification in flight then sees the verified account.
     */
    @Test
    void resendDuringAVerificationSeesTheVerifiedAccount() throws Exception {
        String email = uniqueEmail();
        java.util.UUID userId = registeredUser(email);
        String token = verificationToken(email);

        CountDownLatch release = holdOpen(() -> emailVerification.verify(token, PASSWORD));
        Future<?> resend = pool.submit(() -> emailVerification.resend(userId));

        assertBlocked(resend);
        release.countDown();
        assertFailsWith(resend, "AUTH_EMAIL_ALREADY_VERIFIED");
        assertThat(mailsTo(email))
                .filteredOn(mail -> mail.subject().equals(VERIFICATION_SUBJECT))
                .hasSize(1);
    }

    /** A new reset request during a reset in flight waits, then issues a link that works; the consumed one stays used. */
    @Test
    void resetRequestDuringAResetIssuesAWorkingLink() throws Exception {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String first = resetToken(email);

        CountDownLatch release = holdOpen(() -> passwordReset.reset(first, "Birinci-Yeni-Şifre-1"));
        Future<?> request = pool.submit(() -> passwordReset.requestReset(email));

        assertBlocked(request);
        release.countDown();
        request.get(WAIT_SECONDS, TimeUnit.SECONDS);
        String second = resetToken(email);
        assertThat(second).isNotEqualTo(first);
        assertProblem(resetPassword(first, "Üçüncü-Yeni-Şifre-3"), 400, "AUTH_TOKEN_INVALID");
        assertThat(resetPassword(second, "İkinci-Yeni-Şifre-2")).hasStatus(204);
    }

    /** Runs {@code action} in a transaction that stays open until the returned latch is released. */
    private CountDownLatch holdOpen(Runnable action) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        pool.submit(() -> transaction.executeWithoutResult(status -> {
            action.run();
            done.countDown();
            try {
                release.await(WAIT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        assertThat(done.await(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("first use done")
                .isTrue();
        return release;
    }

    private static void assertBlocked(Future<?> operation) {
        assertThatThrownBy(() -> operation.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
    }

    private static void assertInvalidToken(Future<?> operation) {
        assertFailsWith(operation, "AUTH_TOKEN_INVALID");
    }

    private static void assertFailsWith(Future<?> operation, String code) {
        assertThatThrownBy(() -> operation.get(WAIT_SECONDS, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(DomainException.class)
                .hasMessage(code);
    }
}
