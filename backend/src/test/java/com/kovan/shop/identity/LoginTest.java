package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.identity.domain.OpaqueToken;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** POST /api/v1/auth/login — spec §5, §6.1 "Giriş", acceptance criteria 8, 9, 11 and 14. */
class LoginTest extends AuthApiTest {

    @Autowired
    private JwtDecoder jwtDecoder;

    /** Criterion 8, also for an account that has not verified its e-mail yet. */
    @Test
    void successReturnsAccessTokenAndRefreshCookie() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        MvcTestResult result = login(" " + email.toUpperCase() + " ", PASSWORD);

        assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.expiresIn", v -> assertThat(v).isEqualTo(900));
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");

        String cookie = setCookie(result);
        assertThat(cookie.split("; "))
                .contains("Path=/api/v1/auth", "Max-Age=2592000", "Secure", "HttpOnly", "SameSite=Strict");
        String refreshToken = refreshCookieValue(result);
        assertThat(refreshToken).matches("[A-Za-z0-9_-]{43}");

        Map<String, Object> stored = jdbc.sql("""
                        SELECT user_id, family_id, EXTRACT(EPOCH FROM expires_at - created_at)::bigint AS ttl, revoked_at, created_ip
                        FROM shop.refresh_tokens WHERE token_hash = :hash
                        """)
                .param("hash", OpaqueToken.hash(refreshToken))
                .query()
                .singleRow();
        assertThat(stored).containsEntry("user_id", userId).containsEntry("created_ip", "127.0.0.1");
        assertThat(stored.get("revoked_at")).isNull();
        assertThat(stored).containsEntry("ttl", Duration.ofDays(30).toSeconds());

        String accessToken = accessToken(result);
        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsString("sid"))
                .isEqualTo(stored.get("family_id").toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getClaimAsStringList("perms")).isEmpty();
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("kovan-shop");
        assertThat(jwt.getIssuedAt()).isNotNull();
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(header(accessToken)).contains("\"alg\":\"RS256\"");
    }

    @Test
    void everyLoginStartsANewSession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);

        Session first = loginSession(email, userId);
        Session second = loginSession(email, userId);

        assertThat(jwtDecoder.decode(first.accessToken()).getClaimAsString("sid"))
                .isNotEqualTo(jwtDecoder.decode(second.accessToken()).getClaimAsString("sid"));
        assertThat(first.refreshToken()).isNotEqualTo(second.refreshToken());
    }

    /** Criterion 9: byte-identical answers, so the e-mail's existence does not leak. */
    @Test
    void wrongPasswordAndUnknownEmailAreIndistinguishable() {
        String email = uniqueEmail();
        registeredUser(email);

        MvcTestResult wrongPassword = login(email, "Wrong-Password-123");
        MvcTestResult unknownEmail = login(uniqueEmail(), "Wrong-Password-123");

        assertProblem(wrongPassword, 401, "AUTH_INVALID_CREDENTIALS");
        assertProblem(unknownEmail, 401, "AUTH_INVALID_CREDENTIALS");
        assertThat(wrongPassword.getResponse().getContentAsByteArray())
                .isEqualTo(unknownEmail.getResponse().getContentAsByteArray());
        assertThat(setCookie(wrongPassword)).isNull();
        assertThat(setCookie(unknownEmail)).isNull();
    }

    @Test
    void passwordLongerThanBcryptAcceptsIsAnInvalidCredential() {
        String email = uniqueEmail();
        registeredUser(email);

        assertProblem(login(email, PASSWORD + "x".repeat(80)), 401, "AUTH_INVALID_CREDENTIALS");
    }

    /** Criterion 11. */
    @Test
    void bannedAccountIsDisabledOnlyWithTheRightPassword() {
        String email = uniqueEmail();
        setStatus(registeredUser(email), "BANNED");

        MvcTestResult rightPassword = login(email, PASSWORD);

        assertProblem(rightPassword, 403, "AUTH_ACCOUNT_DISABLED");
        assertThat(setCookie(rightPassword)).isNull();
        assertProblem(login(email, "Wrong-Password-123"), 401, "AUTH_INVALID_CREDENTIALS");
    }

    @Test
    void activeAccountMayLogIn() {
        String email = uniqueEmail();
        setStatus(registeredUser(email), "ACTIVE");

        assertThat(login(email, PASSWORD)).hasStatusOk();
    }

    @Test
    void missingFieldsAreValidationErrors() {
        MvcTestResult result = post("/login", "{\"email\":\"someone@example.com\"}");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.errors[0].field", f -> assertThat(f).isEqualTo("password"));
    }

    /** Criterion 14. */
    @Test
    void withoutXRequestedWithIsRejected() {
        String email = uniqueEmail();
        registeredUser(email);

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(setCookie(result)).isNull();
    }

    @Test
    void staleAccessTokenDoesNotBlockLogin() {
        String email = uniqueEmail();
        registeredUser(email);

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/login")
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .header("Authorization", "Bearer not-a-valid-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))
                .exchange();

        assertThat(result).hasStatusOk();
    }

    private static String header(String jwt) {
        return new String(Base64.getUrlDecoder().decode(jwt.substring(0, jwt.indexOf('.'))), StandardCharsets.UTF_8);
    }
}
