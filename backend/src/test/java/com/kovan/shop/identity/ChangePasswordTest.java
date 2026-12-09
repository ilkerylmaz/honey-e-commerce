package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** POST /me/change-password — spec §6.1 "Şifre değiştirme", acceptance criteria 21 and 22. */
class ChangePasswordTest extends AuthApiTest {

    private static final String NEW_PASSWORD = "Yeni-Petek-Şifresi-7";

    /** Criterion 21: the session that changed the password goes on, the other one ends. */
    @Test
    void changeKeepsThisSessionAndEndsTheOthers() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        Session thisDevice = loginSession(email, userId);
        Session otherDevice = loginSession(email, userId);
        // A rotated token of this session still belongs to it.
        String rotated = refreshCookieValue(postWithCookie("/refresh", thisDevice.refreshToken()));

        MvcTestResult result = changePassword(thisDevice.accessToken(), PASSWORD, NEW_PASSWORD);

        assertThat(result).hasStatus(204);
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        assertThat(postWithCookie("/refresh", rotated)).hasStatusOk();
        assertProblem(postWithCookie("/refresh", otherDevice.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(login(email, PASSWORD), 401, "AUTH_INVALID_CREDENTIALS");
        assertThat(login(email, NEW_PASSWORD)).hasStatusOk();
        assertThat(lastMailTo(email, CHANGED_SUBJECT).text()).doesNotContain("token=");
    }

    /**
     * Criterion 22: a wrong current password changes nothing and is not counted as a failed login: five of them (the
     * rate limit) leave the login unlocked.
     */
    @Test
    void wrongCurrentPasswordIsRejectedAndNotCountedAsAFailedLogin() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        Session session = loginSession(email, userId);

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertProblem(
                    changePassword(session.accessToken(), "Wrong-Password-123", NEW_PASSWORD),
                    400,
                    "AUTH_CURRENT_PASSWORD_INCORRECT");
        }

        assertThat(jdbc.sql("SELECT failed_login_count FROM shop.users WHERE id = :id")
                        .param("id", userId)
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(login(email, PASSWORD)).hasStatusOk();
        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
        assertThat(mailsTo(email)).noneMatch(mail -> mail.subject().equals(CHANGED_SUBJECT));
    }

    @Test
    void newPasswordMustMeetThePolicy() {
        Session session = newSession();

        ProfileTest.assertFieldError(
                changePassword(session.accessToken(), PASSWORD, "password123"), "newPassword", "PASSWORD_TOO_COMMON");
        ProfileTest.assertFieldError(
                changePassword(session.accessToken(), PASSWORD, "kısa"), "newPassword", "PASSWORD_TOO_SHORT");
        // Needs the account's e-mail, so the service checks it.
        ProfileTest.assertFieldError(
                changePassword(session.accessToken(), PASSWORD, session.email().toUpperCase()),
                "newPassword",
                "PASSWORD_TOO_COMMON");
        ProfileTest.assertFieldError(
                changePassword(session.accessToken(), "", NEW_PASSWORD), "currentPassword", "NotBlank");

        assertThat(login(session.email(), PASSWORD)).hasStatusOk();
    }

    @Test
    void withoutTokenIsUnauthenticated() {
        assertProblem(changePassword(null, PASSWORD, NEW_PASSWORD), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void bannedAccountIsTurnedAway() {
        Session session = newSession();
        setStatus(session.userId(), "BANNED");

        assertProblem(changePassword(session.accessToken(), PASSWORD, NEW_PASSWORD), 403, "AUTH_ACCOUNT_DISABLED");
    }
}
