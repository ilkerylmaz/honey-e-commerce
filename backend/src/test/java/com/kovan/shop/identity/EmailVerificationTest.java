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

/** verify-email and resend-verification — spec §6.1, acceptance criteria 1 and 5–7a. */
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
     * Verification no longer ends sessions: the link needs the account's password, so whoever verifies both reads the
     * inbox and knows the password, and a registrant without inbox access cannot be holding a claimed account.
     */
    @Test
    void verificationKeepsTheSessions() {
        Session session = newSession();

        assertThat(verifyEmail(verificationToken(session.email()))).hasStatus(204);

        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.refresh_tokens WHERE user_id = :id AND revoked_at IS NULL")
                        .param("id", session.userId())
                        .query(Integer.class)
                        .single())
                .isOne();
    }

    /** A wrong password gets the answer of an invalid link, and the link stays usable for the right one. */
    @Test
    void wrongPasswordIsAnInvalidLinkAndKeepsItUsable() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);

        for (String password : List.of("Wrong-Password-123", PASSWORD.toUpperCase(), PASSWORD + " ", "ş".repeat(37))) {
            assertProblem(verifyEmail(token, password), 400, "AUTH_TOKEN_INVALID");
        }

        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
        assertThat(emailVerified(userId)).isFalse();
        assertThat(jdbc.sql("SELECT used_at IS NULL FROM shop.user_tokens WHERE token_hash = :hash")
                        .param("hash", OpaqueToken.hash(token))
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(verifyEmail(token, PASSWORD)).hasStatus(204);
        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
    }

    /**
     * Pre-account hijack: someone registers the owner's address with a password of their own. The owner's link alone
     * does not activate that account; the owner takes it over with forgot-password, then verifies with the new
     * password. The registrant's sessions and password stop working, and their name never reaches the owner.
     */
    @Test
    void someoneElsesRegistrationIsTakenOverThroughPasswordReset() {
        String email = uniqueEmail();
        String registrantPassword = "Saldırgan-Şifresi-42";
        String ownerPassword = "Sahibin-Yeni-Şifresi-7";
        UUID userId = registeredUser(email, registrantPassword);
        String registrantRefresh = refreshCookieValue(login(email, registrantPassword));
        String link = verificationToken(email);

        // The owner opens the link but does not know the registrant's password.
        assertProblem(verifyEmail(link, ownerPassword), 400, "AUTH_TOKEN_INVALID");
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");

        // The owner resets the password: the registrant is out, the account stays pending.
        assertThat(forgotPassword(email)).hasStatus(202);
        assertThat(resetPassword(resetToken(email), ownerPassword)).hasStatus(204);
        assertProblem(postWithCookie("/refresh", registrantRefresh), 401, "AUTH_REFRESH_INVALID");
        assertProblem(login(email, registrantPassword), 401, "AUTH_INVALID_CREDENTIALS");
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
        assertThat(emailVerified(userId)).isFalse();
        assertThat(lastMailTo(email, CHANGED_SUBJECT).text())
                .startsWith("Merhaba,")
                .doesNotContain("Ayşe");

        // The original link needs the current password: the registrant's no longer works, the owner's does.
        assertProblem(verifyEmail(link, registrantPassword), 400, "AUTH_TOKEN_INVALID");
        assertThat(verifyEmail(link, ownerPassword)).hasStatus(204);
        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
    }

    /** The owner can also verify with a fresh link after the reset. */
    @Test
    void ownerVerifiesWithAResentLinkAfterAReset() {
        String email = uniqueEmail();
        String ownerPassword = "Sahibin-Yeni-Şifresi-7";
        UUID userId = registeredUser(email, "Saldırgan-Şifresi-42");
        assertThat(forgotPassword(email)).hasStatus(202);
        assertThat(resetPassword(resetToken(email), ownerPassword)).hasStatus(204);
        String accessToken = accessToken(login(email, ownerPassword));

        assertThat(resendVerification(accessToken)).hasStatus(202);
        String resent = verificationToken(email);

        assertProblem(verifyEmail(resent, "Saldırgan-Şifresi-42"), 400, "AUTH_TOKEN_INVALID");
        assertThat(verifyEmail(resent, ownerPassword)).hasStatus(204);
        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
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
    void missingFieldsAreValidationErrors() {
        MvcTestResult result = post("/verify-email", "{}");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(tuple("token", "NotNull"), tuple("password", "NotBlank"));
    }

    /** The password is not checked against the policy, only bounded in length; a failed request keeps the link. */
    @Test
    void blankOrOverlongPasswordIsAValidationError() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        String token = verificationToken(email);

        MvcTestResult blank = verifyEmail(token, " ");
        MvcTestResult overlong = verifyEmail(token, "a".repeat(129));

        assertProblem(blank, 400, "VALIDATION_FAILED");
        assertThat(blank)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("password", "NotBlank"));
        assertProblem(overlong, 400, "VALIDATION_FAILED");
        assertThat(overlong)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("password", "Size"));
        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
        assertThat(verifyEmail(token)).hasStatus(204);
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
                .content("{\"token\":%s,\"password\":%s}".formatted(quoted(verificationToken(email)), quoted(PASSWORD)))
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
                .content("{\"token\":%s,\"password\":%s}".formatted(quoted(verificationToken(email)), quoted(PASSWORD)))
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
