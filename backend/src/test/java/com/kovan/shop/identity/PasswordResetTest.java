package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.identity.domain.OpaqueToken;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** forgot-password and reset-password — spec §6.1 "Şifre sıfırlama", acceptance criteria 19 and 20. */
class PasswordResetTest extends AuthApiTest {

    private static final String NEW_PASSWORD = "Yeni-Petek-Şifresi-7";

    /** Criterion 19: the same answer for every address; only live accounts get a mail. */
    @Test
    void everyAddressGetsTheSameAnswerButOnlyLiveAccountsAMail() {
        String pending = uniqueEmail();
        registeredUser(pending);
        String active = uniqueEmail();
        UUID activeId = registeredUser(active);
        setStatus(activeId, "ACTIVE");
        String banned = uniqueEmail();
        setStatus(registeredUser(banned), "BANNED");
        String deleted = uniqueEmail();
        markDeleted(registeredUser(deleted));
        String unknown = uniqueEmail();

        for (String email : new String[] {pending, active, banned, deleted, unknown}) {
            MvcTestResult result = forgotPassword(" " + email.toUpperCase() + " ");
            assertThat(result).hasStatus(202);
            assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        }

        assertThat(resetMails(pending)).singleElement().satisfies(PasswordResetTest::isResetLink);
        assertThat(resetMails(active)).singleElement().satisfies(PasswordResetTest::isResetLink);
        assertThat(resetMails(banned)).isEmpty();
        assertThat(resetMails(deleted)).isEmpty();
        assertThat(mailsTo(unknown)).isEmpty();
    }

    /** Criterion 20. */
    @Test
    void resetChangesThePasswordAndEndsEverySession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        Session first = loginSession(email, userId);
        Session second = loginSession(email, userId);
        jdbc.sql(
                        "UPDATE shop.users SET failed_login_count = 3, last_failed_login_at = now(), locked_until = now() + interval '10 minutes' WHERE id = :id")
                .param("id", userId)
                .update();
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);

        MvcTestResult result = resetPassword(token, NEW_PASSWORD);

        assertThat(result).hasStatus(204);
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        assertProblem(postWithCookie("/refresh", first.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(postWithCookie("/refresh", second.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(login(email, PASSWORD), 401, "AUTH_INVALID_CREDENTIALS");
        assertThat(login(email, NEW_PASSWORD)).hasStatusOk();
        // The lockout is lifted.
        assertThat(jdbc.sql(
                                "SELECT failed_login_count = 0 AND last_failed_login_at IS NULL AND locked_until IS NULL FROM shop.users WHERE id = :id")
                        .param("id", userId)
                        .query(Boolean.class)
                        .single())
                .isTrue();
        RecordedMail changed = lastMailTo(email, CHANGED_SUBJECT);
        assertThat(changed.subject()).isEqualTo(CHANGED_SUBJECT);
        assertThat(changed.text()).doesNotContain("token=");
        // Single use.
        assertProblem(resetPassword(token, "Başka-Bir-Şifre-99"), 400, "AUTH_TOKEN_INVALID");
    }

    /**
     * A reset does not verify the address: a pending account stays pending, and the "password changed" mail greets
     * without the name, which whoever registered chose. The owner verifies afterwards with the new password.
     */
    @Test
    void resetOfAPendingAccountKeepsItPending() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);

        assertThat(resetPassword(resetToken(email), NEW_PASSWORD)).hasStatus(204);

        assertThat(userStatus(userId)).isEqualTo("PENDING_VERIFICATION");
        assertThat(emailVerified(userId)).isFalse();
        assertThat(lastMailTo(email, CHANGED_SUBJECT).text())
                .startsWith("Merhaba,")
                .doesNotContain("Ayşe");
        assertProblem(verifyEmail(verificationToken(email), PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertThat(verifyEmail(verificationToken(email), NEW_PASSWORD)).hasStatus(204);
        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
    }

    /** A verified account stays active and verified, and its mail uses the stored name. */
    @Test
    void resetOfAVerifiedAccountKeepsItActiveAndUsesTheName() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(verifyEmail(verificationToken(email))).hasStatus(204);
        assertThat(forgotPassword(email)).hasStatus(202);

        assertThat(resetPassword(resetToken(email), NEW_PASSWORD)).hasStatus(204);

        assertThat(userStatus(userId)).isEqualTo("ACTIVE");
        assertThat(emailVerified(userId)).isTrue();
        assertThat(lastMailTo(email, CHANGED_SUBJECT).text()).startsWith("Merhaba Ayşe,");
    }

    @Test
    void bannedAccountStaysBannedAndCannotReset() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);
        setStatus(userId, "BANNED");

        assertProblem(resetPassword(token, NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertThat(userStatus(userId)).isEqualTo("BANNED");
    }

    @Test
    void expiredLinkIsRejected() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);
        clock.advance(Duration.ofHours(1).plusSeconds(1));

        assertProblem(resetPassword(token, NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertThat(login(email, PASSWORD)).hasStatusOk();
    }

    @Test
    void newRequestInvalidatesTheOldLink() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String old = resetToken(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String current = resetToken(email);

        assertProblem(resetPassword(old, NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertThat(resetPassword(current, NEW_PASSWORD)).hasStatus(204);
    }

    @Test
    void verificationTokenCannotResetThePassword() {
        String email = uniqueEmail();
        registeredUser(email);

        assertProblem(resetPassword(verificationToken(email), NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertProblem(resetPassword("abc", NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
        assertProblem(resetPassword(OpaqueToken.generate(), NEW_PASSWORD), 400, "AUTH_TOKEN_INVALID");
    }

    /** Criterion 20: the password rules hold, and a rejected password leaves the link usable. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("badPasswords")
    void newPasswordFollowsThePolicy(String description, String password, String code) {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPassword(email)).hasStatus(202);
        String token = resetToken(email);

        MvcTestResult result = resetPassword(token, password == null ? email.toUpperCase() : password);

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("newPassword", code));
        assertThat(login(email, PASSWORD)).hasStatusOk();
        assertThat(resetPassword(token, NEW_PASSWORD)).hasStatus(204);
    }

    static Stream<Arguments> badPasswords() {
        return Stream.of(
                Arguments.of("too short", "Kısa-1234", "PASSWORD_TOO_SHORT"),
                Arguments.of("73 UTF-8 bytes", "ş".repeat(36) + "a", "PASSWORD_TOO_LONG"),
                Arguments.of("common", "Galatasaray1905", "PASSWORD_TOO_COMMON"),
                Arguments.of("the e-mail itself", null, "PASSWORD_TOO_COMMON"));
    }

    @Test
    void requestsAreValidated() {
        assertProblem(forgotPassword("not-an-email"), 400, "VALIDATION_FAILED");
        assertProblem(post("/forgot-password", "{}"), 400, "VALIDATION_FAILED");
        MvcTestResult reset = post("/reset-password", "{}");
        assertProblem(reset, 400, "VALIDATION_FAILED");
        assertThat(reset)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(tuple("token", "NotNull"), tuple("newPassword", "NotNull"));
    }

    @Test
    void bothNeedXRequestedWith() {
        String email = uniqueEmail();
        registeredUser(email);

        MvcTestResult forgot = mvc.post()
                .uri(AUTH + "/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")
                .exchange();
        MvcTestResult reset = mvc.post()
                .uri(AUTH + "/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + OpaqueToken.generate() + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}")
                .exchange();

        assertProblem(forgot, 403, "AUTH_CSRF_CHECK_FAILED");
        assertProblem(reset, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(resetMails(email)).isEmpty();
    }

    private java.util.List<RecordedMail> resetMails(String email) {
        return mailsTo(email).stream()
                .filter(mail -> mail.subject().equals(RESET_SUBJECT))
                .toList();
    }

    private static void isResetLink(RecordedMail mail) {
        assertThat(mail.text())
                .contains("http://localhost:5173/sifre-sifirla?token=" + mail.token())
                .contains("1 saat");
    }
}
