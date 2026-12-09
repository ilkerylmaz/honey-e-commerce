package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.identity.application.AuthService;
import com.kovan.shop.identity.application.ClientInfo;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Login lockout — spec §6.1 "Giriş", acceptance criteria 10 and 10a. */
class LockoutTest extends AuthApiTest {

    private static final String WRONG = "Wrong-Password-123";
    private static final String LOCKED_SUBJECT = "Hesabınız geçici olarak kilitlendi";
    private static final Duration LOCK = Duration.ofMinutes(15);

    @Autowired
    private AuthService auth;

    /** Criterion 10. */
    @Test
    void fiveFailuresLockTheAccountForFifteenMinutesAndMailTheOwner() {
        clock.freeze();
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertProblem(login(email, WRONG), 401, "AUTH_INVALID_CREDENTIALS");
        }

        Map<String, Object> row = lockRow(userId);
        assertThat(row).containsEntry("failed_login_count", 0).containsEntry("locked", true);
        RecordedMail mail = lastMailTo(email, LOCKED_SUBJECT);
        // Pending account: the name was chosen by whoever registered, so the greeting has none.
        assertThat(mail.text())
                .startsWith("Merhaba,")
                .contains("15 dakika")
                .contains("http://localhost:5173/sifremi-unuttum")
                .doesNotContain("token=");
        assertThat(mail.html()).contains("href=\"http://localhost:5173/sifremi-unuttum\"");

        MvcTestResult locked = login(email, PASSWORD);
        assertProblem(locked, 429, "AUTH_TOO_MANY_ATTEMPTS");
        assertThat(retryAfter(locked)).isEqualTo("900");
        assertThat(setCookie(locked)).isNull();

        clock.advance(LOCK.minusSeconds(1));
        MvcTestResult stillLocked = login(email, PASSWORD);
        assertProblem(stillLocked, 429, "AUTH_TOO_MANY_ATTEMPTS");
        assertThat(retryAfter(stillLocked)).isEqualTo("1");

        clock.advance(Duration.ofSeconds(1));
        assertThat(login(email, PASSWORD)).hasStatusOk();
        assertThat(mailsTo(email))
                .filteredOn(m -> m.subject().equals(LOCKED_SUBJECT))
                .hasSize(1);
    }

    /** The owner's name is used once the address is verified. */
    @Test
    void lockMailGreetsAVerifiedOwnerByName() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(verifyEmail(verificationToken(email))).hasStatus(204);

        for (int attempt = 1; attempt <= 5; attempt++) {
            login(email, WRONG);
        }

        assertThat(lastMailTo(email, LOCKED_SUBJECT).text()).startsWith("Merhaba Ayşe,");
    }

    /** Criterion 10a: every answer for an unknown e-mail equals the one for a registered e-mail, byte for byte. */
    @Test
    void unknownEmailIsLockedWithIdenticalResponses() {
        clock.freeze();
        String known = uniqueEmail();
        registeredUser(known);
        String unknown = uniqueEmail();

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        }
        assertSameResponse(login(known, WRONG), login(unknown, WRONG), 429);
        assertSameResponse(login(known, PASSWORD), login(unknown, PASSWORD), 429);

        clock.advance(Duration.ofMinutes(5));
        assertSameResponse(login(known, WRONG), login(unknown, WRONG), 429);

        clock.advance(Duration.ofMinutes(10));
        assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        assertThat(mailsTo(unknown)).isEmpty();
        assertThat(mailsTo(known))
                .filteredOn(m -> m.subject().equals(LOCKED_SUBJECT))
                .hasSize(1);
    }

    /** A failure counts only within 15 minutes of the previous one; the same for registered and unknown e-mails. */
    @Test
    void failuresFurtherApartThanTheWindowDoNotAddUp() {
        clock.freeze();
        String known = uniqueEmail();
        registeredUser(known);
        String unknown = uniqueEmail();

        for (int attempt = 1; attempt <= 4; attempt++) {
            assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        }
        clock.advance(Duration.ofMinutes(16));
        // The count started again: this is the first failure, and four more do not reach five.
        for (int attempt = 1; attempt <= 4; attempt++) {
            assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        }
        assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        // That was the fifth within the window: now both are locked.
        assertSameResponse(login(known, PASSWORD), login(unknown, PASSWORD), 429);
    }

    @Test
    void failuresWithinTheWindowAddUp() {
        clock.freeze();
        String known = uniqueEmail();
        registeredUser(known);
        String unknown = uniqueEmail();

        for (int attempt = 1; attempt <= 4; attempt++) {
            assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
            clock.advance(Duration.ofMinutes(14));
        }
        assertSameResponse(login(known, WRONG), login(unknown, WRONG), 401);
        assertSameResponse(login(known, PASSWORD), login(unknown, PASSWORD), 429);
    }

    @Test
    void successfulLoginForgetsEarlierFailures() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        for (int attempt = 1; attempt <= 4; attempt++) {
            assertProblem(login(email, WRONG), 401, "AUTH_INVALID_CREDENTIALS");
        }
        assertThat(lockRow(userId)).containsEntry("failed_login_count", 4);
        assertThat(login(email, PASSWORD)).hasStatusOk();
        assertThat(lockRow(userId))
                .containsEntry("failed_login_count", 0)
                .containsEntry("last_failed", false)
                .containsEntry("locked", false);

        for (int attempt = 1; attempt <= 4; attempt++) {
            assertProblem(login(email, WRONG), 401, "AUTH_INVALID_CREDENTIALS");
        }
        assertThat(login(email, PASSWORD)).hasStatusOk();
    }

    /** Spec §6.1 "Şifre sıfırlama": a reset lifts the lock. */
    @Test
    void passwordResetLiftsTheLock() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        for (int attempt = 1; attempt <= 5; attempt++) {
            login(email, WRONG);
        }
        assertProblem(login(email, PASSWORD), 429, "AUTH_TOO_MANY_ATTEMPTS");

        assertThat(forgotPassword(email)).hasStatus(202);
        String newPassword = "Yeni-Petek-Şifresi-7";
        assertThat(resetPassword(resetToken(email), newPassword)).hasStatus(204);

        assertThat(lockRow(userId))
                .containsEntry("failed_login_count", 0)
                .containsEntry("last_failed", false)
                .containsEntry("locked", false);
        assertThat(login(email, newPassword)).hasStatusOk();
    }

    /**
     * Concurrent failures are counted one after the other under the user row lock: exactly five count (the fifth locks),
     * the rest see the lock. One lock, one mail, no optimistic locking failure.
     */
    @Test
    void parallelFailuresLockOnceAndMailOnce() throws Exception {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        ClientInfo client = new ClientInfo("127.0.0.1", "lockout-test");
        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        auth.login(email, WRONG, client);
                        return "SUCCESS";
                    } catch (DomainException ex) {
                        return ex.code();
                    }
                }));
            }
            start.countDown();
            List<String> codes = new ArrayList<>();
            for (Future<String> result : results) {
                // Any other exception (an optimistic locking failure, for one) fails the test here.
                codes.add(result.get(60, TimeUnit.SECONDS));
            }

            assertThat(codes)
                    .containsOnly("AUTH_INVALID_CREDENTIALS", "AUTH_TOO_MANY_ATTEMPTS")
                    .filteredOn("AUTH_INVALID_CREDENTIALS"::equals)
                    .hasSize(5);
        } finally {
            pool.shutdownNow();
        }

        assertThat(lockRow(userId)).containsEntry("locked", true).containsEntry("failed_login_count", 0);
        assertThat(mailsTo(email))
                .filteredOn(m -> m.subject().equals(LOCKED_SUBJECT))
                .hasSize(1);
    }

    /** Decision of 2026-12-09: a wrong password at verify-email does not count towards the lock. */
    @Test
    void wrongPasswordsAtVerifyEmailAreNotCounted() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);

        for (int attempt = 1; attempt <= 6; attempt++) {
            assertProblem(verifyEmail(token, WRONG), 400, "AUTH_TOKEN_INVALID");
        }

        assertThat(lockRow(userId)).containsEntry("failed_login_count", 0).containsEntry("locked", false);
        assertThat(login(email, PASSWORD)).hasStatusOk();
    }

    /** A banned account is locked like any other, but not mailed (as with forgot-password). */
    @Test
    void bannedAccountIsLockedWithoutAMail() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        setStatus(userId, "BANNED");

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertProblem(login(email, WRONG), 401, "AUTH_INVALID_CREDENTIALS");
        }

        assertThat(lockRow(userId)).containsEntry("locked", true);
        assertProblem(login(email, PASSWORD), 429, "AUTH_TOO_MANY_ATTEMPTS");
        assertThat(mailsTo(email)).noneMatch(m -> m.subject().equals(LOCKED_SUBJECT));
    }

    /** At most one lock mail per 24 hours: keeping an account locked cannot flood its owner's inbox. */
    @Test
    void lockMailIsSentAtMostOncePerDay() {
        clock.freeze();
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        lockAccount(email);
        assertThat(lockMails(email)).hasSize(1);

        clock.advance(LOCK);
        lockAccount(email);
        assertThat(lockRow(userId)).containsEntry("locked", true);
        clock.advance(Duration.ofHours(23));
        lockAccount(email);
        assertThat(lockMails(email)).hasSize(1);

        clock.advance(Duration.ofHours(1));
        lockAccount(email);
        assertThat(lockMails(email)).hasSize(2);
    }

    /** Security review: the lock is checked before the ban, so a locked banned account answers 429, never 403. */
    @Test
    void lockedBannedAccountGetsTooManyAttemptsEvenWithTheRightPassword() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        lockAccount(email);
        setStatus(userId, "BANNED");

        assertProblem(login(email, PASSWORD), 429, "AUTH_TOO_MANY_ATTEMPTS");
        clock.advance(LOCK);
        assertProblem(login(email, PASSWORD), 403, "AUTH_ACCOUNT_DISABLED");
    }

    /** An over-long password is a validation error before any lookup: the same answer, account or not, and not counted. */
    @Test
    void overLongPasswordIsRejectedAlikeForEveryEmail() {
        String known = uniqueEmail();
        UUID userId = registeredUser(known);
        String password = "x".repeat(1025);

        MvcTestResult forKnown = login(known, password);
        MvcTestResult forUnknown = login(uniqueEmail(), password);

        assertProblem(forKnown, 400, "VALIDATION_FAILED");
        assertThat(forKnown)
                .bodyJson()
                .hasPathSatisfying("$.errors[0].field", f -> assertThat(f).isEqualTo("password"));
        assertThat(forUnknown.getResponse().getContentAsByteArray())
                .isEqualTo(forKnown.getResponse().getContentAsByteArray());
        assertThat(lockRow(userId)).containsEntry("failed_login_count", 0);
        assertThat(login(known, "x".repeat(1024))).hasStatus(401);
    }

    private void lockAccount(String email) {
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertProblem(login(email, WRONG), 401, "AUTH_INVALID_CREDENTIALS");
        }
    }

    private List<RecordedMail> lockMails(String email) {
        return mailsTo(email).stream()
                .filter(m -> m.subject().equals(LOCKED_SUBJECT))
                .toList();
    }

    private void assertSameResponse(MvcTestResult known, MvcTestResult unknown, int status) {
        assertProblem(known, status, status == 429 ? "AUTH_TOO_MANY_ATTEMPTS" : "AUTH_INVALID_CREDENTIALS");
        assertThat(unknown).hasStatus(status);
        assertThat(unknown.getResponse().getContentAsByteArray())
                .isEqualTo(known.getResponse().getContentAsByteArray());
        assertThat(retryAfter(unknown)).isEqualTo(retryAfter(known));
        assertThat(unknown.getResponse().getHeaderNames())
                .containsExactlyInAnyOrderElementsOf(known.getResponse().getHeaderNames());
        if (status == 429) {
            assertThat(retryAfter(known)).matches("[1-9][0-9]*");
        }
    }

    private static String retryAfter(MvcTestResult result) {
        return result.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
    }

    private Map<String, Object> lockRow(UUID userId) {
        return jdbc.sql("""
                        SELECT failed_login_count,
                               last_failed_login_at IS NOT NULL AS last_failed,
                               locked_until IS NOT NULL AND locked_until > :now AS locked
                        FROM shop.users WHERE id = :id
                        """)
                .param("id", userId)
                .param("now", java.sql.Timestamp.from(clock.instant()))
                .query()
                .singleRow();
    }
}
