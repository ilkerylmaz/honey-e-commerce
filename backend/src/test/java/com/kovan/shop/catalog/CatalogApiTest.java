package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.TestUsers;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.common.domain.Permissions;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the catalog API like the frontend does and reads the results. Rate limit buckets start empty in each test. */
abstract class CatalogApiTest extends IntegrationTest {

    static final String PRODUCTS = "/api/v1/products";
    static final String CATEGORIES = "/api/v1/categories";
    static final String ADMIN = "/api/v1/admin";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    MutableClock clock;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    RateLimiter rateLimiter;

    CatalogFixtures fixtures;

    /** The admin of this test: catalog:write, a fixed user id for the events. */
    final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void prepareCatalogTest() {
        rateLimiter.reset();
        fixtures = new CatalogFixtures(jdbc);
        TestUsers.insertAdmin(jdbc, adminId);
    }

    @AfterEach
    void resetCatalogClock() {
        clock.reset();
    }

    // --- storefront ---

    MvcTestResult get(String uri) {
        return mvc.get().uri(uri).exchange();
    }

    /** Taken as written, for query strings that are already percent-encoded ({@code %00}). */
    MvcTestResult getEncoded(String uri) {
        return mvc.get().uri(URI.create(uri)).exchange();
    }

    JsonNode getOk(String uri) {
        MvcTestResult result = get(uri);
        assertThat(result).hasStatusOk();
        return body(result);
    }

    /** The slugs of a page, in order. */
    static List<String> slugs(JsonNode page) {
        List<String> slugs = new ArrayList<>();
        page.path("content").forEach(item -> slugs.add(item.path("slug").asString()));
        return slugs;
    }

    // --- admin ---

    MvcTestResult admin(HttpMethod method, String path, String jsonBody) {
        MockMvcRequestBuilder request = mvc.method(method)
                // Taken as written: query strings in tests are already encoded.
                .uri(URI.create(ADMIN + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(adminId, Permissions.CATALOG_WRITE));
        if (jsonBody != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
        }
        return request.exchange();
    }

    MvcTestResult adminGet(String path) {
        return admin(HttpMethod.GET, path, null);
    }

    MvcTestResult adminPost(String path, String jsonBody) {
        return admin(HttpMethod.POST, path, jsonBody);
    }

    MvcTestResult adminPut(String path, String jsonBody) {
        return admin(HttpMethod.PUT, path, jsonBody);
    }

    MvcTestResult adminPatch(String path, String jsonBody) {
        return admin(HttpMethod.PATCH, path, jsonBody);
    }

    MvcTestResult adminDelete(String path) {
        return admin(HttpMethod.DELETE, path, null);
    }

    JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    /** An access token as AuthService issues it. The user need not exist, unless an admin change is logged. */
    String token(UUID userId, String... permissions) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of(permissions.length == 0 ? "CUSTOMER" : "ADMIN"))
                .claim("perms", List.of(permissions))
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    static void assertFieldErrors(MvcTestResult result, Tuple... errors) {
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(errors);
    }

    // --- request bodies ---

    static String categoryBody(String slug, boolean active) {
        return """
                {"sortOrder":3,"isActive":%s,"translations":{"tr":{"slug":"%s","name":"Bal","description":"Ham bal"}}}""".formatted(active, slug);
    }

    static String variantBody(String sku, Integer weightGrams, String packaging, String price) {
        return """
                {"sku":"%s","weightGrams":%s,"packaging":%s,"price":"%s","stockQuantity":10,"lowStockThreshold":3}""".formatted(sku, weightGrams, packaging == null ? "null" : "\"" + packaging + "\"", price);
    }

    static String productBody(UUID categoryId, String slug, String name, String... variants) {
        return """
                {"categoryId":"%s","productType":"HONEY","taxRate":1,"originRegion":"Karadeniz","harvestYear":2025,\
                "translations":{"tr":{"slug":"%s","name":"%s","shortDescription":"Kısa","description":"**Uzun**"}},\
                "variants":[%s]}""".formatted(categoryId, slug, name, String.join(",", variants));
    }

    /** Creates a category through the admin API and returns its id. */
    UUID createCategory() {
        MvcTestResult created = adminPost("/categories", categoryBody(CatalogFixtures.uniqueSlug("kat"), true));
        assertThat(created).hasStatus(201);
        return UUID.fromString(body(created).path("id").asString());
    }
}
