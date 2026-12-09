package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Rate limits of the auth endpoints — spec §6.3, acceptance criterion 31. Each test uses its own peer addresses, so that
 * the limits of one test never depend on another (AuthApiTest also clears the buckets before each test).
 */
class RateLimitTest extends AuthApiTest {

    private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(1);

    @Test
    void loginIsLimitedPerIp() {
        String ip = newIp();
        for (int i = 0; i < 20; i++) {
            // A different unknown e-mail each time, so that the lockout does not interfere.
            assertProblem(loginFrom(ip, uniqueEmail()), 401, "AUTH_INVALID_CREDENTIALS");
        }

        assertRateLimited(loginFrom(ip, uniqueEmail()), 60);
        assertProblem(loginFrom(newIp(), uniqueEmail()), 401, "AUTH_INVALID_CREDENTIALS");
    }

    @Test
    void registerIsLimitedPerIp() {
        String ip = newIp();
        for (int i = 0; i < 5; i++) {
            assertThat(postFrom(ip, "/register", registerBody(uniqueEmail(), PASSWORD, true, true, false)))
                    .hasStatus(202);
        }

        String rejected = uniqueEmail();
        assertRateLimited(postFrom(ip, "/register", registerBody(rejected, PASSWORD, true, true, false)), 3600);
        assertThat(jdbc.sql("SELECT count(*) FROM shop.users WHERE email = :email")
                        .param("email", rejected)
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(postFrom(newIp(), "/register", registerBody(uniqueEmail(), PASSWORD, true, true, false)))
                .hasStatus(202);
    }

    @Test
    void forgotPasswordIsLimitedPerIp() {
        String ip = newIp();
        for (int i = 0; i < 10; i++) {
            assertThat(forgotPasswordFrom(ip, uniqueEmail())).hasStatus(202);
        }

        assertRateLimited(forgotPasswordFrom(ip, uniqueEmail()), 3600);
    }

    /** The e-mail limit holds whichever addresses the requests come from; it compares the normalised e-mail. */
    @Test
    void forgotPasswordIsLimitedPerEmailAcrossIps() {
        String email = uniqueEmail();
        registeredUser(email);
        assertThat(forgotPasswordFrom(newIp(), email)).hasStatus(202);
        assertThat(forgotPasswordFrom(newIp(), email.toUpperCase())).hasStatus(202);
        assertThat(forgotPasswordFrom(newIp(), " " + email + " ")).hasStatus(202);

        assertRateLimited(forgotPasswordFrom(newIp(), email), 3600);
        assertThat(mailsTo(email))
                .filteredOn(m -> m.subject().equals(RESET_SUBJECT))
                .hasSize(3);
        assertThat(forgotPasswordFrom(newIp(), uniqueEmail())).hasStatus(202);
    }

    @Test
    void resendVerificationIsLimitedPerUser() {
        Session session = newSession();
        for (int i = 0; i < 3; i++) {
            assertThat(resendVerification(session.accessToken())).hasStatus(202);
        }

        assertRateLimited(resendVerification(session.accessToken()), 3600);
        assertThat(resendVerification(newSession().accessToken())).hasStatus(202);
    }

    @Test
    void refreshIsLimitedPerIp() {
        String ip = newIp();
        for (int i = 0; i < 60; i++) {
            assertProblem(withIp(ip, "/refresh"), 401, "AUTH_REFRESH_INVALID");
        }

        MvcTestResult limited = withIp(ip, "/refresh");
        assertRateLimited(limited, 60);
        assertThat(setCookie(limited)).isNull();
        assertProblem(withIp(newIp(), "/refresh"), 401, "AUTH_REFRESH_INVALID");
    }

    @Test
    void verifyEmailIsLimitedPerIp() {
        String ip = newIp();
        String body = "{\"token\":\"invalid\",\"password\":\"Wrong-Password-123\"}";
        for (int i = 0; i < 20; i++) {
            assertProblem(postFrom(ip, "/verify-email", body), 400, "AUTH_TOKEN_INVALID");
        }

        assertRateLimited(postFrom(ip, "/verify-email", body), 3600);
        assertProblem(postFrom(newIp(), "/verify-email", body), 400, "AUTH_TOKEN_INVALID");
    }

    @Test
    void resetPasswordIsLimitedPerIp() {
        String ip = newIp();
        String body = "{\"token\":\"invalid\",\"newPassword\":\"Yeni-Petek-Şifresi-7\"}";
        for (int i = 0; i < 20; i++) {
            assertProblem(postFrom(ip, "/reset-password", body), 400, "AUTH_TOKEN_INVALID");
        }

        assertRateLimited(postFrom(ip, "/reset-password", body), 3600);
        assertProblem(postFrom(newIp(), "/reset-password", body), 400, "AUTH_TOKEN_INVALID");
    }

    /** The limit is checked before the business logic: a limited login does not count as a failed attempt. */
    @Test
    void limitedLoginIsNotCountedAsAFailure() {
        String ip = newIp();
        String email = uniqueEmail();
        registeredUser(email);
        for (int i = 0; i < 20; i++) {
            loginFrom(ip, uniqueEmail());
        }
        for (int i = 0; i < 5; i++) {
            assertRateLimited(loginFrom(ip, email), 60);
        }

        assertThat(jdbc.sql("SELECT failed_login_count FROM shop.users WHERE email = :email")
                        .param("email", email)
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    @Test
    void logoutIsLimitedPerIp() {
        String ip = newIp();
        for (int i = 0; i < 30; i++) {
            assertThat(withIp(ip, "/logout")).hasStatus(204);
        }

        assertRateLimited(withIp(ip, "/logout"), 60);
        assertThat(withIp(newIp(), "/logout")).hasStatus(204);
    }

    @Test
    void logoutAllIsLimitedPerIp() {
        String ip = newIp();
        String accessToken = newSession().accessToken();
        for (int i = 0; i < 30; i++) {
            assertThat(logoutAllFrom(ip, accessToken)).hasStatus(204);
        }

        assertRateLimited(logoutAllFrom(ip, accessToken), 60);
        assertThat(logoutAllFrom(newIp(), accessToken)).hasStatus(204);
    }

    /** Per user, whatever the outcome (here a wrong current password), so guessing it is bounded. */
    @Test
    void changePasswordIsLimitedPerUser() {
        Session session = newSession();
        for (int i = 0; i < 5; i++) {
            assertProblem(
                    changePassword(session.accessToken(), "Wrong-Password-123", "Yeni-Petek-Şifresi-7"),
                    400,
                    "AUTH_CURRENT_PASSWORD_INCORRECT");
        }

        assertRateLimited(changePassword(session.accessToken(), PASSWORD, "Yeni-Petek-Şifresi-7"), 900);
        assertThat(login(session.email(), PASSWORD)).hasStatusOk();
        assertProblem(
                changePassword(newSession().accessToken(), "Wrong-Password-123", "Yeni-Petek-Şifresi-7"),
                400,
                "AUTH_CURRENT_PASSWORD_INCORRECT");
    }

    @Test
    void profileUpdateIsLimitedPerUser() {
        Session session = newSession();
        for (int i = 0; i < 30; i++) {
            assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":%s}".formatted(i % 2 == 0)))
                    .hasStatusOk();
        }

        assertRateLimited(patchAs(session.accessToken(), ME, "{\"firstName\":\"Zeynep\"}"), 900);
        assertThat(jdbc.sql("SELECT first_name FROM shop.users WHERE id = :id")
                        .param("id", session.userId())
                        .query(String.class)
                        .single())
                .isEqualTo("Ayşe");
        assertThat(patchAs(newSession().accessToken(), ME, "{}")).hasStatusOk();
    }

    @Test
    void deletionIsLimitedPerUser() {
        Session session = newSession();
        for (int i = 0; i < 5; i++) {
            assertProblem(
                    deleteAccount(session.accessToken(), "Wrong-Password-123"), 400, "AUTH_CURRENT_PASSWORD_INCORRECT");
        }

        assertRateLimited(deleteAccount(session.accessToken(), PASSWORD), 900);
        assertThat(userStatus(session.userId())).isEqualTo("PENDING_VERIFICATION");
        assertProblem(
                deleteAccount(newSession().accessToken(), "Wrong-Password-123"),
                400,
                "AUTH_CURRENT_PASSWORD_INCORRECT");
    }

    /** Every address of an IPv6 /64 shares one bucket; another /64 has its own. */
    @Test
    void ipv6AddressesAreLimitedPerSlash64() {
        for (int i = 0; i < 20; i++) {
            assertProblem(
                    loginFrom("2001:db8:aa:bb::" + Integer.toHexString(i + 1), uniqueEmail()),
                    401,
                    "AUTH_INVALID_CREDENTIALS");
        }

        assertRateLimited(loginFrom("2001:db8:aa:bb:ffff:ffff:ffff:ffff", uniqueEmail()), 60);
        assertProblem(loginFrom("2001:db8:aa:bc::1", uniqueEmail()), 401, "AUTH_INVALID_CREDENTIALS");
    }

    private MvcTestResult logoutAllFrom(String ip, String accessToken) {
        return mvc.post()
                .uri(AUTH + "/logout-all")
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .exchange();
    }

    private static void assertRateLimited(MvcTestResult result, long maxSeconds) {
        assertProblem(result, 429, "RATE_LIMITED");
        String retryAfter = result.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(retryAfter).as("Retry-After").matches("[1-9][0-9]*");
        assertThat(Long.parseLong(retryAfter)).isLessThanOrEqualTo(maxSeconds);
    }

    private MvcTestResult loginFrom(String ip, String email) {
        return postFrom(ip, "/login", "{\"email\":%s,\"password\":\"Wrong-Password-123\"}".formatted(quoted(email)));
    }

    private MvcTestResult forgotPasswordFrom(String ip, String email) {
        return postFrom(ip, "/forgot-password", "{\"email\":%s}".formatted(quoted(email)));
    }

    private MvcTestResult postFrom(String ip, String path, String body) {
        return mvc.post()
                .uri(AUTH + path)
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .exchange();
    }

    private MvcTestResult withIp(String ip, String path) {
        return mvc.post()
                .uri(AUTH + path)
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .exchange();
    }

    private static String newIp() {
        int n = NEXT_ADDRESS.getAndIncrement();
        return "10.31." + (n / 250) + "." + (n % 250 + 1);
    }
}
