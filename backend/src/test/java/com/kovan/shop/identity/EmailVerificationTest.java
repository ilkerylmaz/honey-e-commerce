package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.identity.domain.OpaqueToken;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** verify-email and resend-verification — spec §6.1, acceptance criteria 1 and 5–7. */
class EmailVerificationTest extends AuthApiTest {

    /** Criterion 1: the mail goes out, on the task executor, with a link to the frontend carrying the token. */
    @Test
    void registrationSendsTheVerificationMail() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        RecordedMail mail = lastMailTo(email, VERIFICATION_SUBJECT);

        assertThat(mail.subject()).isEqualTo(VERIFICATION_SUBJECT);
        assertThat(mail.from()).isEqualTo("Kovan <no-reply@kovan.local>");
        assertThat(mail.thread()).startsWith("task-");
        String token = mail.token();
        assertThat(OpaqueToken.isWellFormed(token)).isTrue();
        assertThat(mail.text())
                // Generic greeting: the name was chosen by whoever registered, who may not own the address.
                .startsWith("Merhaba,")
                .doesNotContain("Ayşe")
                .contains("http://localhost:5173/eposta-dogrula?token=" + token)
                .contains("24 saat");
        assertThat(mail.html()).contains("href=\"http://localhost:5173/eposta-dogrula?token=" + token + "\"");
        // Only the hash is stored.
        assertThat(tokens(userId))
                .extracting(t -> t.get("type"), t -> t.get("token_hash"))
                .containsExactly(tuple("EMAIL_VERIFY", OpaqueToken.hash(token)));
        assertThat(jdbc.sql("SELECT count(*) FROM shop.user_tokens WHERE token_hash = :raw")
                        .param("raw", token)
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    /** Criterion 5. */
    @Test
    void validLinkActivatesTheAccountOnce() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);

        MvcTestResult result = verifyEmail(token);

        assertThat(result).hasStatus(204);
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
        assertThat(emailVerified(userId)).isTrue();
        assertProblem(verifyEmail(token), 400, "AUTH_TOKEN_INVALID");
    }

    /**
     * Activation ends the sessions of the pending account: if someone else registered the address, they lose access
     * once the owner claims it.
     */
    @Test
    void verificationEndsTheSessionsOfThePendingAccount() {
        Session session = newSession();

        assertThat(verifyEmail(verificationToken(session.email()))).hasStatus(204);

        assertProblem(postWithCookie("/refresh", session.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertThat(jdbc.sql("SELECT count(*) FROM shop.refresh_tokens WHERE user_id = :id AND revoked_at IS NULL")
                        .param("id", session.userId())
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(login(session.email(), PASSWORD)).hasStatusOk();
    }

    /** Criterion 6. */
    @Test
    void expiredLinkIsRejected() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);
        clock.advance(Duration.ofHours(24).plusSeconds(1));

        assertProblem(verifyEmail(token), 400, "AUTH_TOKEN_INVALID");
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
    }

    @Test
    void linkJustBeforeExpiryStillWorks() {
        String email = uniqueEmail();
        registeredUser(email);
        String token = verificationToken(email);
        clock.advance(Duration.ofHours(24).minusMinutes(1));

        assertThat(verifyEmail(token)).hasStatus(204);
    }

    /** Criterion 7: a resent link replaces the old one. */
    @Test
    void resendingInvalidatesTheOldLink() {
        Session session = newSession();
        String old = verificationToken(session.email());

        MvcTestResult result = resendVerification(session.accessToken());

        assertThat(result).hasStatus(202);
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        List<RecordedMail> sent = mailsTo(session.email());
        assertThat(sent)
                .hasSize(2)
                .allSatisfy(mail -> assertThat(mail.subject()).isEqualTo(VERIFICATION_SUBJECT));
        String current = sent.getLast().token();
        assertThat(current).isNotEqualTo(old);
        assertProblem(verifyEmail(old), 400, "AUTH_TOKEN_INVALID");
        assertThat(verifyEmail(current)).hasStatus(204);
    }

    /** Criterion 7: nothing to verify any more. */
    @Test
    void resendForVerifiedAccountIsAConflict() {
        Session session = newSession();
        assertThat(verifyEmail(verificationToken(session.email()))).hasStatus(204);
        int before = mailsTo(session.email()).size();

        assertProblem(resendVerification(session.accessToken()), 409, "AUTH_EMAIL_ALREADY_VERIFIED");
        assertThat(mailsTo(session.email())).hasSize(before);
    }

    @Test
    void resendNeedsAnAccessToken() {
        assertProblem(resendVerification(null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(resendVerification("not-a-jwt"), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void resendNeedsXRequestedWith() {
        Session session = newSession();

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/resend-verification")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(mailsTo(session.email())).hasSize(1);
    }

    /** An access token outlives a ban by up to 15 minutes. */
    @Test
    void resendForBannedAccountIsRefused() {
        Session session = newSession();
        setStatus(session.userId(), "BANNED");

        assertProblem(resendVerification(session.accessToken()), 403, "AUTH_ACCOUNT_DISABLED");
        assertThat(mailsTo(session.email())).hasSize(1);
    }

    @Test
    void resendForDeletedAccountIsUnauthenticated() {
        Session session = newSession();
        markDeleted(session.userId());

        assertProblem(resendVerification(session.accessToken()), 401, "AUTH_UNAUTHENTICATED");
    }

    /** Malformed, unknown and wrong-type tokens get the same answer as used and expired ones. */
    @Test
    void anyOtherTokenIsInvalid() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String resetToken = resetToken(email);

        for (String token : List.of("", "abc", "x".repeat(43) + "=", OpaqueToken.generate(), resetToken)) {
            assertProblem(verifyEmail(token), 400, "AUTH_TOKEN_INVALID");
        }
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
    }

    @Test
    void linkOfABannedAccountIsInvalid() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);
        setStatus(userId, "BANNED");

        assertProblem(verifyEmail(token), 400, "AUTH_TOKEN_INVALID");
        assertThat(userStatus(userId)).isEqualTo("BANNED");
    }

    @Test
    void missingTokenIsAValidationError() {
        MvcTestResult result = post("/verify-email", "{}");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("token", "NotNull"));
    }

    /** Public: a stale Authorization header does not get in the way. */
    @Test
    void verifyIgnoresAnyAccessToken() {
        String email = uniqueEmail();
        registeredUser(email);

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/verify-email")
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.garbage")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + verificationToken(email) + "\"}")
                .exchange();

        assertThat(result).hasStatus(204);
    }

    @Test
    void verifyNeedsXRequestedWith() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + verificationToken(email) + "\"}")
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
    }

    private List<Map<String, Object>> tokens(UUID userId) {
        return jdbc.sql("SELECT type, token_hash FROM shop.user_tokens WHERE user_id = :userId")
                .param("userId", userId)
                .query()
                .listOfRows();
    }
}
