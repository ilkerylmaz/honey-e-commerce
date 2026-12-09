package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.TestJwtKeys;
import com.kovan.shop.TestProbeController;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.common.infrastructure.security.JwtConfig;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Permission based authorization and the security error responses — acceptance criterion 29, spec §5. */
class AuthorizationTest extends AuthApiTest {

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtConfig.JwtKeys jwtKeys;

    private static final String ADMIN_PROBE = TestProbeController.ADMIN;
    private static final String FRONTEND = "http://localhost:5173";

    @Test
    void customerIsDenied() {
        assertProblem(get(ADMIN_PROBE, newSession().accessToken()), 403, "AUTH_ACCESS_DENIED");
    }

    @Test
    void adminIsAllowed() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        jdbc.sql(
                        "INSERT INTO shop.user_roles (user_id, role_id) SELECT :userId, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("userId", userId)
                .update();
        Session admin = loginSession(email, userId);

        MvcTestResult result = get(ADMIN_PROBE, admin.accessToken());

        assertThat(result).hasStatusOk().bodyText().isEqualTo("ok");
    }

    @Test
    void withoutTokenIsUnauthenticated() {
        assertProblem(get(ADMIN_PROBE, null), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void expiredTokenIsUnauthenticated() {
        String token = newSession().accessToken();
        clock.advance(Duration.ofMinutes(16));

        assertProblem(get(ADMIN_PROBE, token), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void tokenSignedByAnotherKeyIsUnauthenticated() {
        TestJwtKeys foreign = TestJwtKeys.generate();
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withKeyPair(
                        (RSAPublicKey) foreign.keyPair().getPublic(),
                        (RSAPrivateKey) foreign.keyPair().getPrivate())
                .build();
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("ADMIN"))
                .claim("perms", List.of("dashboard:read"))
                .build();
        String forged = encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();

        assertProblem(get(ADMIN_PROBE, forged), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void malformedTokenIsUnauthenticated() {
        assertProblem(get(ADMIN_PROBE, "not.a.jwt"), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void authenticatedRequestToAnUnknownApiPathIsNotFound() {
        assertProblem(get("/api/v1/nothing-here", newSession().accessToken()), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void pathsOutsideTheApiAreDeniedAsNotFound() {
        assertProblem(get("/internal/anything", null), 404, "RESOURCE_NOT_FOUND");
        assertProblem(get("/internal/anything", newSession().accessToken()), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void locationsArePublic() {
        assertThat(get("/api/v1/locations/cities", null)).hasStatusOk();
        assertThat(get("/api/v1/locations/cities/6/districts", null)).hasStatusOk();
        // The account endpoints next to them are not public.
        assertProblem(get("/api/v1/me", null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(get("/api/v1/me/addresses", null), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void authEndpointsAllowCredentialedCorsFromTheFrontend() {
        MvcTestResult result = preflight(AUTH + "/refresh", FRONTEND);

        assertThat(result).hasStatusOk();
        assertThat(result).hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND);
        assertThat(result).hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
        assertThat(result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS))
                .containsIgnoringCase("X-Requested-With");
    }

    @Test
    void otherApiEndpointsAllowCorsWithoutCredentials() {
        MvcTestResult result = preflight(ADMIN_PROBE, FRONTEND);

        assertThat(result).hasStatusOk();
        assertThat(result).hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND);
        assertThat(result).doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);
    }

    @Test
    void unknownOriginsGetNoCors() {
        MvcTestResult result = preflight(AUTH + "/login", "http://evil.example");

        assertThat(result).hasStatus(403).doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    /** Defence in depth: the URL rule keeps customers out even where an admin handler forgot @PreAuthorize. */
    @Test
    void customerIsDeniedOnAnAdminPathWithoutPreAuthorize() {
        assertProblem(
                get(TestProbeController.ADMIN_UNANNOTATED, newSession().accessToken()), 403, "AUTH_ACCESS_DENIED");
        assertProblem(get(TestProbeController.ADMIN_UNANNOTATED, null), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void adminPassesTheUrlRule() {
        assertThat(get(TestProbeController.ADMIN_UNANNOTATED, adminSession().accessToken()))
                .hasStatusOk();
    }

    /** Documents the default: outside /api/v1/admin an authenticated user needs no particular permission. */
    @Test
    void customerMayUseOrdinaryAuthenticatedEndpoints() {
        assertThat(get(TestProbeController.AUTHENTICATED, newSession().accessToken()))
                .hasStatusOk()
                .bodyText()
                .isEqualTo("ok");
        assertProblem(get(TestProbeController.AUTHENTICATED, null), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void unsignedTokenIsUnauthenticated() {
        String header = base64Url("{\"alg\":\"none\"}");
        String claims = base64Url("""
                {"iss":"kovan-shop","sub":"%s","exp":%d,"perms":["dashboard:read"],"roles":["ADMIN"]}
                """.formatted(
                        UUID.randomUUID(), clock.instant().plusSeconds(600).getEpochSecond()));

        assertProblem(get(ADMIN_PROBE, header + "." + claims + "."), 401, "AUTH_UNAUTHENTICATED");
    }

    /** Algorithm confusion: an HMAC signature keyed with the (public) RSA key must not be accepted. */
    @Test
    void hs256TokenKeyedWithThePublicKeyIsUnauthenticated() throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS256),
                new JWTClaimsSet.Builder()
                        .issuer("kovan-shop")
                        .subject(UUID.randomUUID().toString())
                        .issueTime(Date.from(clock.instant()))
                        .expirationTime(Date.from(clock.instant().plusSeconds(600)))
                        .claim("perms", List.of("dashboard:read"))
                        .build());
        jwt.sign(new MACSigner(jwtKeys.publicKey().getEncoded()));

        assertProblem(get(ADMIN_PROBE, jwt.serialize()), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void tokenFromAnotherIssuerIsUnauthenticated() {
        Instant now = clock.instant();
        String token = sign(adminClaims(now).issuer("someone-else").expiresAt(now.plusSeconds(600)));

        assertProblem(get(ADMIN_PROBE, token), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void tokenWithoutExpiryIsUnauthenticated() {
        String token = sign(adminClaims(clock.instant()).issuer("kovan-shop"));

        assertProblem(get(ADMIN_PROBE, token), 401, "AUTH_UNAUTHENTICATED");
    }

    /** The positive control for the forged-token tests: the same claims, correctly issued, pass. */
    @Test
    void correctlySignedAdminClaimsAreAccepted() {
        Instant now = clock.instant();
        String token = sign(adminClaims(now).issuer("kovan-shop").expiresAt(now.plusSeconds(600)));

        assertThat(get(ADMIN_PROBE, token)).hasStatusOk();
    }

    /** An encoded path reaches the same controller, so it must also meet the X-Requested-With check. */
    @Test
    void encodedAuthPathStillNeedsXRequestedWith() {
        MvcTestResult withoutHeader =
                mvc.post().uri(URI.create("/api/v1/%61uth/refresh")).exchange();
        MvcTestResult withHeader = mvc.post()
                .uri(URI.create("/api/v1/%61uth/refresh"))
                .header(X_REQUESTED_WITH, "XMLHttpRequest")
                .exchange();

        assertProblem(withoutHeader, 403, "AUTH_CSRF_CHECK_FAILED");
        // With the header it is routed to the refresh endpoint, which rejects the missing cookie.
        assertProblem(withHeader, 401, "AUTH_REFRESH_INVALID");
    }

    /** The admin URL rule lists the permissions in code; they must match the seeded ones. */
    @Test
    void permissionConstantsMatchTheDatabase() {
        assertThat(jdbc.sql("SELECT code FROM shop.permissions")
                        .query(String.class)
                        .list())
                .containsExactlyInAnyOrderElementsOf(Permissions.ALL);
    }

    private Session adminSession() {
        String email = uniqueEmail();
        UUID userId = registeredUser(email);
        jdbc.sql(
                        "INSERT INTO shop.user_roles (user_id, role_id) SELECT :userId, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("userId", userId)
                .update();
        return loginSession(email, userId);
    }

    private JwtClaimsSet.Builder adminClaims(Instant now) {
        return JwtClaimsSet.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("ADMIN"))
                .claim("perms", List.of("dashboard:read"));
    }

    private String sign(JwtClaimsSet.Builder claims) {
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
                .getTokenValue();
    }

    private static String base64Url(String json) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(json.strip().getBytes(StandardCharsets.UTF_8));
    }

    private MvcTestResult get(String path, String accessToken) {
        var request = mvc.get().uri(path);
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.exchange();
    }

    private MvcTestResult preflight(String path, String origin) {
        return mvc.options()
                .uri(path)
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-requested-with")
                .exchange();
    }
}
