package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the auth endpoints the way the frontend does (JSON, X-Requested-With) and reads the results. */
abstract class AuthApiTest extends IntegrationTest {

    static final String PASSWORD = "Bal-Kovanı-2026!";
    static final String AUTH = "/api/v1/auth";
    static final String X_REQUESTED_WITH = "X-Requested-With";
    static final String COOKIE = "refresh_token";

    private static final Pattern COOKIE_VALUE = Pattern.compile("^refresh_token=([^;]*)");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    @Autowired
    JsonMapper json;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    MvcTestResult post(String path, String body) {
        return mvc.post()
                .uri(AUTH + path)
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    MvcTestResult postWithCookie(String path, String refreshToken) {
        var request = mvc.post().uri(AUTH + path).header(X_REQUESTED_WITH, "XMLHttpRequest");
        if (refreshToken != null) {
            request = request.cookie(new Cookie(COOKIE, refreshToken));
        }
        return request.exchange();
    }

    MvcTestResult register(String email, String password) {
        return post("/register", registerBody(email, password, true, true, false));
    }

    static String registerBody(
            String email, String password, Object membership, Object privacy, Object commercialMessages) {
        return """
                {"email":%s,"password":%s,"firstName":"Ayşe","lastName":"Yılmaz",
                 "acceptMembershipAgreement":%s,"acceptPrivacyNotice":%s,"commercialMessageConsent":%s}
                """.formatted(quoted(email), quoted(password), membership, privacy, commercialMessages);
    }

    MvcTestResult login(String email, String password) {
        return post("/login", "{\"email\":%s,\"password\":%s}".formatted(quoted(email), quoted(password)));
    }

    /** Registers a new account and returns its id. */
    UUID registeredUser(String email) {
        assertThat(register(email, PASSWORD)).hasStatus(202);
        return userId(email);
    }

    /** Registers a new account, logs in and returns the session. */
    Session newSession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        return loginSession(email, userId);
    }

    Session loginSession(String email, UUID userId) {
        MvcTestResult result = login(email, PASSWORD);
        assertThat(result).hasStatusOk();
        return new Session(userId, email, accessToken(result), refreshCookieValue(result));
    }

    UUID userId(String email) {
        return jdbc.sql("SELECT id FROM shop.users WHERE email = :email")
                .param("email", email)
                .query(UUID.class)
                .single();
    }

    void setStatus(UUID userId, String status) {
        jdbc.sql("UPDATE shop.users SET status = :status WHERE id = :id")
                .param("status", status)
                .param("id", userId)
                .update();
    }

    String accessToken(MvcTestResult result) {
        return body(result).get("accessToken").asString();
    }

    JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    static String setCookie(MvcTestResult result) {
        return result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    }

    static String refreshCookieValue(MvcTestResult result) {
        String header = setCookie(result);
        assertThat(header).as("Set-Cookie").isNotNull();
        Matcher matcher = COOKIE_VALUE.matcher(header);
        assertThat(matcher.find()).as(header).isTrue();
        return matcher.group(1);
    }

    static void assertCookieCleared(MvcTestResult result) {
        assertThat(setCookie(result))
                .startsWith(COOKIE + "=;")
                .contains("Max-Age=0", "Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict");
    }

    static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.type", type -> assertThat(type).isEqualTo("about:blank"))
                .hasPathSatisfying("$.status", value -> assertThat(value).isEqualTo(status))
                .hasPathSatisfying("$.code", value -> assertThat(value).isEqualTo(code))
                .hasPath("$.title")
                .hasPath("$.instance")
                .doesNotHavePath("$.detail");
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    record Session(UUID userId, String email, String accessToken, String refreshToken) {}
}
