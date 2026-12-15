package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.catalog.CatalogFixtures;
import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the cart and favorites API as a customer of its own ({@link #userId}) or as a guest. */
abstract class CartApiTest extends IntegrationTest {

    static final String CART = "/api/v1/cart";
    static final String ITEMS = CART + "/items";
    static final String PREVIEW = CART + "/preview";
    static final String MERGE = CART + "/merge";
    static final String FAVORITES = "/api/v1/me/favorites";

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
    CategoryRow category;
    UUID userId;

    @BeforeEach
    void prepareCartTest() {
        rateLimiter.reset();
        fixtures = new CatalogFixtures(jdbc);
        category = fixtures.category();
        userId = customer();
    }

    @AfterEach
    void resetCartClock() {
        clock.reset();
    }

    // --- data ---

    /** A user row is all the cart needs; the token is issued here. */
    UUID customer() {
        return jdbc.sql("""
                        INSERT INTO shop.users (email, password_hash, status, created_at, updated_at)
                        VALUES (:email, 'x', 'ACTIVE', now(), now()) RETURNING id
                        """)
                .param("email", "cart-" + UUID.randomUUID() + "@example.com")
                .query(UUID.class)
                .single();
    }

    /** A product with this one variant; returns the variant's id. */
    UUID variant(String price, int stock) {
        return product(price, stock).variantIds().getFirst();
    }

    ProductRow product(String price, int stock) {
        return fixtures.product(category.id())
                .variant(new Variant(250, null, "GLASS", price, null, stock, 5, true, 0))
                .create();
    }

    void setStock(UUID variantId, int stock) {
        jdbc.sql("UPDATE shop.product_variants SET stock_quantity = :stock WHERE id = :id")
                .param("stock", stock)
                .param("id", variantId)
                .update();
    }

    void setVariantActive(UUID variantId, boolean active) {
        jdbc.sql("UPDATE shop.product_variants SET is_active = :active WHERE id = :id")
                .param("active", active)
                .param("id", variantId)
                .update();
    }

    void setProductActive(UUID productId, boolean active) {
        jdbc.sql("UPDATE shop.products SET is_active = :active WHERE id = :id")
                .param("active", active)
                .param("id", productId)
                .update();
    }

    int count(String table, UUID ofUser) {
        return jdbc.sql("SELECT count(*) FROM shop." + table + " WHERE user_id = :id")
                .param("id", ofUser)
                .query(Integer.class)
                .single();
    }

    // --- requests ---

    MvcTestResult call(HttpMethod method, String path, UUID user, String body) {
        var request = mvc.method(method).uri(path);
        if (user != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(user));
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    MvcTestResult preview(String... items) {
        return call(HttpMethod.POST, PREVIEW, null, "{\"items\":[" + String.join(",", items) + "]}");
    }

    MvcTestResult getCart() {
        return call(HttpMethod.GET, CART, userId, null);
    }

    MvcTestResult add(UUID variantId, int quantity) {
        return call(HttpMethod.POST, ITEMS, userId, item(variantId, quantity));
    }

    MvcTestResult update(UUID variantId, int quantity) {
        return call(HttpMethod.PUT, ITEMS + "/" + variantId, userId, "{\"quantity\":" + quantity + "}");
    }

    MvcTestResult remove(UUID variantId) {
        return call(HttpMethod.DELETE, ITEMS + "/" + variantId, userId, null);
    }

    MvcTestResult merge(UUID mergeId, String... items) {
        return call(
                HttpMethod.POST,
                MERGE,
                userId,
                "{\"mergeId\":\"%s\",\"items\":[%s]}".formatted(mergeId, String.join(",", items)));
    }

    static String item(UUID variantId, int quantity) {
        return "{\"variantId\":\"%s\",\"quantity\":%d}".formatted(variantId, quantity);
    }

    String token(UUID user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(user.toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("CUSTOMER"))
                .claim("perms", List.of())
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    // --- answers ---

    JsonNode ok(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    /** The lines as "variantId x quantity", in order. */
    static List<String> lines(JsonNode cart) {
        return cart.path("lines")
                .valueStream()
                .map(line -> line.path("variantId").asString() + " x "
                        + line.path("quantity").asInt())
                .toList();
    }

    static String line(UUID variantId, int quantity) {
        return variantId + " x " + quantity;
    }

    /** The notices as "code variantId", with the quantity if there is one. */
    static List<String> notices(JsonNode cart) {
        return cart.path("notices")
                .valueStream()
                .map(notice -> Arrays.asList(
                                notice.path("code").asString(),
                                notice.path("variantId").asString(),
                                notice.path("quantity").isNumber()
                                        ? notice.path("quantity").asString()
                                        : "")
                        .stream()
                        .filter(part -> !part.isEmpty())
                        .collect(Collectors.joining(" ")))
                .toList();
    }

    static String amount(JsonNode cart, String field) {
        return cart.path("summary").path(field).asString();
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
}
