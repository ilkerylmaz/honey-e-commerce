package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.identity.domain.OpaqueToken;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** refresh, logout, logout-all — spec §5, ADR-0003, acceptance criteria 12–16. */
class RefreshAndLogoutTest extends AuthApiTest {

    @Autowired
    private JwtDecoder jwtDecoder;

    /** Criterion 12. */
    @Test
    void refreshRotatesTheTokenWithinTheSession() {
        Session session = newSession();

        MvcTestResult result = postWithCookie("/refresh", session.refreshToken());

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.expiresIn", v -> assertThat(v).isEqualTo(900));
        String next = refreshCookieValue(result);
        assertThat(next).isNotEqualTo(session.refreshToken());
        assertThat(setCookie(result).split("; "))
                .contains("Path=/api/v1/auth", "Max-Age=2592000", "Secure", "HttpOnly", "SameSite=Strict");

        Map<String, Object> old = token(session.refreshToken());
        Map<String, Object> successor = token(next);
        assertThat(old.get("revoked_at")).isNotNull();
        assertThat(old.get("last_used_at")).isNotNull();
        assertThat(old).containsEntry("replaced_by_id", successor.get("id"));
        assertThat(successor).containsEntry("family_id", old.get("family_id"));
        assertThat(successor.get("revoked_at")).isNull();

        String sid = jwtDecoder.decode(accessToken(result)).getClaimAsString("sid");
        assertThat(sid)
                .isEqualTo(jwtDecoder.decode(session.accessToken()).getClaimAsString("sid"))
                .isEqualTo(old.get("family_id").toString());
        assertThat(postWithCookie("/refresh", next)).hasStatusOk();
    }

    /** Criterion 13: reuse of a rotated token revokes the whole family, including its newest token. */
    @Test
    void reusingARotatedTokenEndsTheSession() {
        Session session = newSession();
        String next = refreshCookieValue(postWithCookie("/refresh", session.refreshToken()));

        MvcTestResult reuse = postWithCookie("/refresh", session.refreshToken());

        assertProblem(reuse, 401, "AUTH_REFRESH_INVALID");
        assertCookieCleared(reuse);
        assertThat(token(next).get("revoked_at")).isNotNull();
        assertProblem(postWithCookie("/refresh", next), 401, "AUTH_REFRESH_INVALID");
    }

    @Test
    void expiredTokenIsRejected() {
        Session session = newSession();
        clock.advance(Duration.ofDays(30).plusSeconds(1));

        MvcTestResult result = postWithCookie("/refresh", session.refreshToken());

        assertProblem(result, 401, "AUTH_REFRESH_INVALID");
        assertCookieCleared(result);
    }

    @Test
    void tokenJustBeforeExpiryStillWorks() {
        Session session = newSession();
        clock.advance(Duration.ofDays(30).minusMinutes(1));

        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
    }

    @Test
    void missingUnknownOrMalformedCookieIsRejected() {
        for (String cookie : new String[] {null, OpaqueToken.generate(), "garbage", ""}) {
            MvcTestResult result = postWithCookie("/refresh", cookie);
            assertProblem(result, 401, "AUTH_REFRESH_INVALID");
            assertCookieCleared(result);
        }
    }

    @Test
    void bannedUserCannotRefreshAndLosesTheSession() {
        Session session = newSession();
        setStatus(session.userId(), "BANNED");

        assertProblem(postWithCookie("/refresh", session.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertThat(token(session.refreshToken()).get("revoked_at")).isNotNull();
    }

    @Test
    void deletedUserCannotRefreshAndLosesTheSession() {
        Session session = newSession();
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", session.userId())
                .update();

        MvcTestResult result = postWithCookie("/refresh", session.refreshToken());

        assertProblem(result, 401, "AUTH_REFRESH_INVALID");
        assertCookieCleared(result);
        assertThat(token(session.refreshToken()).get("revoked_at")).isNotNull();
    }

    /** Spec §5: a session ends 90 days after login, however often it is rotated; the cookie never outlives it. */
    @Test
    void sessionEndsNinetyDaysAfterLoginDespiteRotation() {
        Session session = newSession();
        String current = session.refreshToken();
        for (int i = 0; i < 2; i++) {
            clock.advance(Duration.ofDays(29));
            MvcTestResult result = postWithCookie("/refresh", current);
            assertThat(result).hasStatusOk();
            assertThat(maxAge(result)).isEqualTo(Duration.ofDays(30).toSeconds());
            current = refreshCookieValue(result);
        }

        // Day 87: the new token may only live until day 90.
        clock.advance(Duration.ofDays(29));
        MvcTestResult capped = postWithCookie("/refresh", current);
        assertThat(capped).hasStatusOk();
        assertThat(maxAge(capped))
                .isBetween(
                        Duration.ofDays(3).minusMinutes(1).toSeconds(),
                        Duration.ofDays(3).toSeconds());
        current = refreshCookieValue(capped);
        assertThat(jdbc.sql("""
                        SELECT expires_at = session_started_at + interval '90 days' FROM shop.refresh_tokens
                        WHERE token_hash = :hash
                        """)
                        .param("hash", OpaqueToken.hash(current))
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(jdbc.sql("""
                        SELECT count(DISTINCT session_started_at) FROM shop.refresh_tokens
                        WHERE family_id = (SELECT family_id FROM shop.refresh_tokens WHERE token_hash = :hash)
                        """)
                        .param("hash", OpaqueToken.hash(current))
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);

        clock.advance(Duration.ofDays(3));
        MvcTestResult ended = postWithCookie("/refresh", current);

        assertProblem(ended, 401, "AUTH_REFRESH_INVALID");
        assertCookieCleared(ended);
        assertThat(token(current).get("revoked_at")).isNotNull();
    }

    /** Criterion 14. */
    @Test
    void refreshWithoutXRequestedWithIsRejected() {
        Session session = newSession();

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/refresh")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, session.refreshToken()))
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(token(session.refreshToken()).get("revoked_at")).isNull();
    }

    /** The frontend may still send an expired access token along; refresh must not care. */
    @Test
    void refreshIgnoresAnExpiredAccessToken() {
        Session session = newSession();
        clock.advance(Duration.ofMinutes(20));

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/refresh")
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, session.refreshToken()))
                .exchange();

        assertThat(result).hasStatusOk();
    }

    /** Criterion 15: logout ends this session only. */
    @Test
    void logoutEndsOnlyThisSession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        Session laptop = loginSession(email, userId);
        Session phone = loginSession(email, userId);

        MvcTestResult result = postWithCookie("/logout", laptop.refreshToken());

        assertThat(result).hasStatus(204);
        assertCookieCleared(result);
        assertProblem(postWithCookie("/refresh", laptop.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertThat(postWithCookie("/refresh", phone.refreshToken())).hasStatusOk();
    }

    @Test
    void logoutWithoutCookieStillSucceeds() {
        MvcTestResult result = postWithCookie("/logout", null);

        assertThat(result).hasStatus(204);
        assertCookieCleared(result);
    }

    @Test
    void logoutWithoutXRequestedWithIsRejected() {
        Session session = newSession();

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/logout")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, session.refreshToken()))
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
    }

    /** Criterion 16. */
    @Test
    void logoutAllEndsEverySession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        Session laptop = loginSession(email, userId);
        Session phone = loginSession(email, userId);
        Session other = newSession();

        MvcTestResult result = logoutAll(laptop.accessToken());

        assertThat(result).hasStatus(204);
        assertCookieCleared(result);
        assertProblem(postWithCookie("/refresh", laptop.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertProblem(postWithCookie("/refresh", phone.refreshToken()), 401, "AUTH_REFRESH_INVALID");
        assertThat(postWithCookie("/refresh", other.refreshToken())).hasStatusOk();
    }

    @Test
    void logoutAllNeedsAnAccessToken() {
        Session session = newSession();

        assertProblem(logoutAll(null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(logoutAll("not-a-token"), 401, "AUTH_UNAUTHENTICATED");

        clock.advance(Duration.ofMinutes(16));
        assertProblem(logoutAll(session.accessToken()), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void logoutAllWithoutXRequestedWithIsRejected() {
        Session session = newSession();

        MvcTestResult result = mvc.post()
                .uri(AUTH + "/logout-all")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                .exchange();

        assertProblem(result, 403, "AUTH_CSRF_CHECK_FAILED");
        assertThat(postWithCookie("/refresh", session.refreshToken())).hasStatusOk();
    }

    private MvcTestResult logoutAll(String accessToken) {
        var request = mvc.post().uri(AUTH + "/logout-all").header(X_REQUESTED_WITH, "XMLHttpRequest");
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.exchange();
    }

    private static long maxAge(MvcTestResult result) {
        Matcher matcher = Pattern.compile("Max-Age=(\\d+)").matcher(setCookie(result));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private Map<String, Object> token(String refreshToken) {
        return jdbc.sql("""
                        SELECT id, family_id, revoked_at, replaced_by_id, last_used_at
                        FROM shop.refresh_tokens WHERE token_hash = :hash
                        """)
                .param("hash", OpaqueToken.hash(refreshToken))
                .query()
                .singleRow();
    }
}
