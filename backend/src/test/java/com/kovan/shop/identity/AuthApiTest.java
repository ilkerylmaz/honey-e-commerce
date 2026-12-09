package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.AsyncTasks;
import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.RecordingMailSender;
import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.identity.application.LoginThrottle;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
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
    static final String ME = "/api/v1/me";
    static final String ADDRESSES = ME + "/addresses";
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

    @Autowired
    RecordingMailSender mails;

    @Autowired
    AsyncTasks asyncTasks;

    @Autowired
    RateLimiter rateLimiter;

    @Autowired
    LoginThrottle loginThrottle;

    /**
     * Tests share one context and the 127.0.0.1 peer address: start each with empty rate limit buckets and no in-memory
     * failed-login counters.
     */
    @BeforeEach
    void resetLimits() {
        rateLimiter.reset();
        loginThrottle.reset();
    }

    @AfterEach
    void resetClock() {
        clock.reset();
        mails.reset();
    }

    /** All mails sent to {@code email} so far, after the pending asynchronous sends have finished. */
    List<RecordedMail> mailsTo(String email) {
        asyncTasks.awaitIdle();
        return mails.sentTo(email);
    }

    static final String VERIFICATION_SUBJECT = "E-posta adresinizi doğrulayın";
    static final String EXISTING_ACCOUNT_SUBJECT = "Bu e-posta adresiyle zaten bir hesabınız var";
    static final String RESET_SUBJECT = "Şifre sıfırlama isteği";
    static final String CHANGED_SUBJECT = "Şifreniz değiştirildi";

    /**
     * The newest mail with this subject to {@code email}, which must exist. Selected by subject because mails of one
     * request sequence are sent concurrently and may arrive in any order.
     */
    RecordedMail lastMailTo(String email, String subject) {
        List<RecordedMail> sent = mailsTo(email).stream()
                .filter(mail -> mail.subject().equals(subject))
                .toList();
        assertThat(sent).as("mails '%s' to the address", subject).isNotEmpty();
        return sent.getLast();
    }

    String verificationToken(String email) {
        return lastMailTo(email, VERIFICATION_SUBJECT).token();
    }

    String resetToken(String email) {
        return lastMailTo(email, RESET_SUBJECT).token();
    }

    /** With {@link #PASSWORD}, which every account of {@link #registeredUser} has. */
    MvcTestResult verifyEmail(String token) {
        return verifyEmail(token, PASSWORD);
    }

    MvcTestResult verifyEmail(String token, String password) {
        return post("/verify-email", "{\"token\":%s,\"password\":%s}".formatted(quoted(token), quoted(password)));
    }

    MvcTestResult forgotPassword(String email) {
        return post("/forgot-password", "{\"email\":%s}".formatted(quoted(email)));
    }

    MvcTestResult resetPassword(String token, String newPassword) {
        return post(
                "/reset-password", "{\"token\":%s,\"newPassword\":%s}".formatted(quoted(token), quoted(newPassword)));
    }

    MvcTestResult resendVerification(String accessToken) {
        var request = mvc.post().uri(AUTH + "/resend-verification").header(X_REQUESTED_WITH, "XMLHttpRequest");
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.exchange();
    }

    boolean emailVerified(UUID userId) {
        return jdbc.sql("SELECT email_verified_at IS NOT NULL FROM shop.users WHERE id = :id")
                .param("id", userId)
                .query(Boolean.class)
                .single();
    }

    String userStatus(UUID userId) {
        return jdbc.sql("SELECT status FROM shop.users WHERE id = :id")
                .param("id", userId)
                .query(String.class)
                .single();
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

    /** A request to {@code path} (absolute, e.g. {@link #ME}) with the access token, if any; JSON body if not null. */
    MvcTestResult bearer(HttpMethod method, String path, String accessToken, String body) {
        var request = mvc.method(method).uri(path);
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    MvcTestResult getAs(String accessToken, String path) {
        return bearer(HttpMethod.GET, path, accessToken, null);
    }

    MvcTestResult postAs(String accessToken, String path, String body) {
        return bearer(HttpMethod.POST, path, accessToken, body);
    }

    MvcTestResult putAs(String accessToken, String path, String body) {
        return bearer(HttpMethod.PUT, path, accessToken, body);
    }

    MvcTestResult patchAs(String accessToken, String path, String body) {
        return bearer(HttpMethod.PATCH, path, accessToken, body);
    }

    MvcTestResult deleteAs(String accessToken, String path) {
        return bearer(HttpMethod.DELETE, path, accessToken, null);
    }

    MvcTestResult changePassword(String accessToken, String currentPassword, String newPassword) {
        return postAs(
                accessToken,
                ME + "/change-password",
                "{\"currentPassword\":%s,\"newPassword\":%s}".formatted(quoted(currentPassword), quoted(newPassword)));
    }

    MvcTestResult deleteAccount(String accessToken, String password) {
        return postAs(accessToken, ME + "/deletion", "{\"password\":%s}".formatted(quoted(password)));
    }

    int districtId(int cityId, String name) {
        return jdbc.sql("SELECT id FROM shop.districts WHERE city_id = :cityId AND name = :name")
                .param("cityId", cityId)
                .param("name", name)
                .query(Integer.class)
                .single();
    }

    /** A valid address in Çankaya, Ankara; {@code isDefault} null leaves the field out. */
    String addressBody(String title, Boolean isDefault) {
        return addressBody(title, districtId(6, "Çankaya"), isDefault);
    }

    static String addressBody(String title, int districtId, Boolean isDefault) {
        return """
                {"title":%s,"fullName":"Ayşe Yılmaz","phone":"+905321234567","districtId":%d,
                 "addressLine":"Atatürk Bulvarı No: 1 Daire: 2","postalCode":"06420"%s}
                """.formatted(quoted(title), districtId, isDefault == null ? "" : ",\"isDefault\":" + isDefault);
    }

    /** An ACTIVE account with the ADMIN role (besides CUSTOMER), logged in. */
    Session activeAdminSession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        setStatus(userId, "ACTIVE");
        jdbc.sql(
                        "INSERT INTO shop.user_roles (user_id, role_id) SELECT :userId, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("userId", userId)
                .update();
        return loginSession(email, userId);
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
        return registeredUser(email, PASSWORD);
    }

    UUID registeredUser(String email, String password) {
        assertThat(register(email, password)).hasStatus(202);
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

    /**
     * DELETED with deleted_at, but keeping the e-mail: real deletion (1.5) anonymises it, so this exercises the status
     * guards behind that.
     */
    void markDeleted(UUID userId) {
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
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

    static String quoted(String value) {
        return value == null
                ? "null"
                : "\""
                        + value.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace("\n", "\\n")
                                .replace("\r", "\\r")
                                .replace("\t", "\\t")
                        + "\"";
    }

    record Session(UUID userId, String email, String accessToken, String refreshToken) {}
}
