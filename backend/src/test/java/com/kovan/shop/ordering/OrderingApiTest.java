package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.catalog.CatalogFixtures;
import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.common.domain.Permissions;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks out and reads orders as a verified customer with an address ({@link #buyer}). Shipping costs 49.00 and is free
 * from 750.00 on (V9).
 */
public abstract class OrderingApiTest extends IntegrationTest {

    protected static final String CHECKOUT = "/api/v1/checkout";
    protected static final String ORDERS = "/api/v1/orders";
    protected static final String ADMIN_ORDERS = "/api/v1/admin/orders";

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected JwtEncoder jwtEncoder;

    @Autowired
    protected RateLimiter rateLimiter;

    protected CatalogFixtures fixtures;
    protected CategoryRow category;
    protected Buyer buyer;

    public record Buyer(UUID id, UUID addressId) {}

    @BeforeEach
    protected void prepareOrderingTest() {
        rateLimiter.reset();
        fixtures = new CatalogFixtures(jdbc);
        category = fixtures.category();
        buyer = buyer();
    }

    @AfterEach
    protected void resetOrderingClock() {
        clock.reset();
    }

    // --- data ---

    protected Buyer buyer() {
        UUID id = jdbc.sql("""
                        INSERT INTO shop.users (email, password_hash, first_name, last_name, status, email_verified_at,
                                                created_at, updated_at)
                        VALUES (:email, 'x', 'Ada', 'Arı', 'ACTIVE', now(), now(), now()) RETURNING id
                        """)
                .param("email", "order-" + UUID.randomUUID() + "@example.com")
                .query(UUID.class)
                .single();
        return new Buyer(id, address(id, "Çiçek Sokak No 1"));
    }

    /** An account that really has the role. */
    protected UUID newAdmin() {
        UUID id = buyer().id();
        jdbc.sql("INSERT INTO shop.user_roles (user_id, role_id) SELECT :id, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("id", id)
                .update();
        return id;
    }

    protected UUID address(UUID userId, String addressLine) {
        return jdbc.sql("""
                        INSERT INTO shop.addresses (user_id, title, full_name, phone, district_id, address_line,
                                                    postal_code, is_default, created_at, updated_at)
                        VALUES (:userId, 'Ev', 'Ada Arı', '+905551112233',
                                (SELECT min(id) FROM shop.districts), :line, '53200', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("line", addressLine)
                .query(UUID.class)
                .single();
    }

    protected UUID variant(String price, int stock) {
        return product(price, stock).variantIds().getFirst();
    }

    protected ProductRow product(String price, int stock) {
        return fixtures.product(category.id())
                .name("Kestane Balı")
                .origin("Karadeniz")
                .images(1)
                .variant(new Variant(250, null, "GLASS", price, null, stock, 5, true, 0))
                .create();
    }

    /** Puts a line into the stored cart without going through the cart's rules. */
    protected void inCart(Buyer who, UUID variantId, int quantity) {
        jdbc.sql("""
                        INSERT INTO shop.carts (user_id, created_at, updated_at) VALUES (:userId, now(), now())
                        ON CONFLICT (user_id) DO NOTHING
                        """).param("userId", who.id()).update();
        jdbc.sql("""
                        INSERT INTO shop.cart_items (cart_id, variant_id, quantity, added_at, updated_at)
                        SELECT c.id, :variantId, :quantity, clock_timestamp(), now() FROM shop.carts c
                        WHERE c.user_id = :userId
                        """)
                .param("userId", who.id())
                .param("variantId", variantId)
                .param("quantity", quantity)
                .update();
    }

    protected int cartQuantity(Buyer who, UUID variantId) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(i.quantity), 0) FROM shop.cart_items i JOIN shop.carts c ON c.id = i.cart_id
                        WHERE c.user_id = :userId AND i.variant_id = :variantId
                        """)
                .param("userId", who.id())
                .param("variantId", variantId)
                .query(Integer.class)
                .single();
    }

    protected int stock(UUID variantId) {
        return jdbc.sql("SELECT stock_quantity FROM shop.product_variants WHERE id = :id")
                .param("id", variantId)
                .query(Integer.class)
                .single();
    }

    protected void setPrice(UUID variantId, String price) {
        jdbc.sql("UPDATE shop.product_variants SET price = CAST(:price AS numeric) WHERE id = :id")
                .param("price", price)
                .param("id", variantId)
                .update();
    }

    protected int orderCount(Buyer who) {
        return jdbc.sql("SELECT count(*) FROM shop.orders WHERE user_id = :id")
                .param("id", who.id())
                .query(Integer.class)
                .single();
    }

    protected String status(String number) {
        return jdbc.sql("SELECT status FROM shop.orders WHERE order_number = :number")
                .param("number", number)
                .query(String.class)
                .single();
    }

    /** "from>to reason by", oldest first; "-" for NULL, "customer" for the one who placed the order. */
    protected List<String> history(String number) {
        return jdbc.sql("""
                        SELECT COALESCE(h.from_status, '-') || '>' || h.to_status || ' ' || COALESCE(h.reason, '-')
                               || ' ' || CASE WHEN h.changed_by IS NULL THEN '-'
                                              WHEN h.changed_by = o.user_id THEN 'customer' ELSE 'other' END
                        FROM shop.order_status_history h JOIN shop.orders o ON o.id = h.order_id
                        WHERE o.order_number = :number ORDER BY h.created_at
                        """).param("number", number).query(String.class).list();
    }

    /** "ACTION before after" of what was logged about the order, oldest first. */
    protected List<String> logs(String number) {
        return jdbc.sql("""
                        SELECT action || ' ' || before::text || ' ' || after::text FROM shop.audit_logs
                        WHERE entity_type = 'ORDER' AND entity_label = :number
                          AND entity_id = (SELECT id FROM shop.orders WHERE order_number = :number)
                        ORDER BY created_at
                        """).param("number", number).query(String.class).list();
    }

    /** Back to the seeded values (V9), which the other tests count on; the settings are the same for all of them. */
    protected void restoreShippingSettings() {
        jdbc.sql("""
                        UPDATE shop.store_settings SET updated_by = NULL,
                          value = CASE key WHEN 'shipping.flat_fee' THEN '"49.00"' ELSE '"750.00"' END::jsonb
                        WHERE key IN ('shipping.flat_fee', 'shipping.free_threshold')
                        """).update();
    }

    /** As after the 3D Secure step, while the bank is asked for the money (spec F4 §5.3). */
    protected void startCapture(String number) {
        jdbc.sql("UPDATE shop.orders SET capture_started_at = now() WHERE order_number = :number")
                .param("number", number)
                .update();
    }

    protected void markPaid(String number) {
        jdbc.sql("""
                        UPDATE shop.orders SET status = 'PAID', paid_at = now(), paid_card_last4 = '0008',
                               paid_card_association = 'MASTER_CARD'
                        WHERE order_number = :number
                        """).param("number", number).update();
    }

    // --- requests ---

    protected MvcTestResult checkout(String expectedTotal) {
        return checkout(buyer, UUID.randomUUID(), expectedTotal);
    }

    protected MvcTestResult checkout(Buyer who, UUID key, String expectedTotal) {
        return checkoutWith(who, key.toString(), body(who.addressId(), null, null, expectedTotal));
    }

    /** @param key null for none */
    protected MvcTestResult checkoutWith(Buyer who, String key, String body) {
        var request = mvc.post()
                .uri(CHECKOUT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(who.id()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return request.exchange();
    }

    protected static String body(UUID shipping, UUID billing, String note, String expectedTotal) {
        return """
                {"shippingAddressId":"%s","billingAddressId":%s,"customerNote":%s,"preInformationAccepted":true,\
                "distanceSalesAccepted":true,"expectedTotal":"%s"}""".formatted(shipping, quoted(billing), quoted(note), expectedTotal);
    }

    private static String quoted(Object value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    /** @param who null for a guest */
    protected MvcTestResult call(HttpMethod method, String path, Buyer who) {
        var request = mvc.method(method).uri(path);
        if (who != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(who.id()));
        }
        return request.exchange();
    }

    /** @param path below {@link #ADMIN_ORDERS}, taken as written: query strings are already encoded */
    protected MvcTestResult asAdmin(UUID who, HttpMethod method, String path, String body) {
        var request = mvc.method(method)
                .uri(URI.create(ADMIN_ORDERS + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(who, Permissions.ORDER_MANAGE));
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    protected MvcTestResult getOrder(String number) {
        return call(HttpMethod.GET, ORDERS + "/" + number, buyer);
    }

    protected MvcTestResult cancel(String number) {
        return call(HttpMethod.POST, ORDERS + "/" + number + "/cancel", buyer);
    }

    /** An access token as AuthService issues it; with a permission it is an admin's. */
    protected String token(UUID user, String... permissions) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(user.toString())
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

    // --- answers ---

    /** The order of a checkout that has to succeed. */
    protected JsonNode placed(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return read(result);
    }

    protected JsonNode ok(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        return read(result);
    }

    protected static String number(JsonNode order) {
        return order.path("number").asString();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    /** As the database keeps it. */
    protected Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    protected static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    protected static void assertFieldErrors(MvcTestResult result, Tuple... errors) {
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(errors);
    }
}
