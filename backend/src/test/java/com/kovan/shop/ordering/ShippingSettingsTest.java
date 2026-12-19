package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.common.domain.Permissions;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * Admins change what shipping costs (spec F5 §5.7). Acceptance criteria 22, 27 and 28. The endpoints belong to the cart;
 * the test is here because what they change shows at the checkout.
 */
class ShippingSettingsTest extends OrderingApiTest {

    private static final String SETTINGS = "/api/v1/admin/settings/shipping";
    private static final String SHIPPING = "/api/v1/shipping";

    private UUID admin;

    @BeforeEach
    void insertAdmin() {
        admin = newAdmin();
    }

    @AfterEach
    void restoreSettings() {
        restoreShippingSettings();
    }

    // --- criterion 27 ---

    @Test
    void aChangeShowsEverywhereAtOnceButNotInPlacedOrders() {
        inCart(buyer, variant("100.00", 5), 1);
        JsonNode order = placed(checkout("149.00"));
        Buyer other = buyer();
        inCart(other, variant("500.00", 5), 1);
        assertThat(cart(other).path("shippingFee").asString()).isEqualTo("49.00");

        assertThat(amounts(ok(change("59.9", "500")))).isEqualTo("59.90 from 500.00");

        assertThat(amounts(ok(request(HttpMethod.GET, SETTINGS, adminToken(), null))))
                .isEqualTo("59.90 from 500.00");
        assertThat(amounts(ok(request(HttpMethod.GET, SHIPPING, null, null)))).isEqualTo("59.90 from 500.00");
        JsonNode summary = cart(other);
        assertThat(summary.path("shippingFee").asString()).isEqualTo("0.00");
        assertThat(summary.path("freeShippingThreshold").asString()).isEqualTo("500.00");
        // The customer still has the old total on the screen.
        assertProblem(checkout(other, UUID.randomUUID(), "549.00"), 409, "CHECKOUT_TOTAL_CHANGED");
        assertThat(placed(checkout(other, UUID.randomUUID(), "500.00"))
                        .path("shippingFee")
                        .asString())
                .isEqualTo("0.00");
        assertThat(ok(getOrder(number(order)))).isEqualTo(order);
    }

    @ParameterizedTest(name = "fee {0}, free from {1}")
    @CsvSource({"49.00, 0.00", "0.00, 750.00"})
    void shippingCanBeFreeForEverybody(String flatFee, String freeThreshold) {
        ok(change(flatFee, freeThreshold));
        inCart(buyer, variant("10.00", 5), 1);

        JsonNode summary = cart(buyer);

        assertThat(summary.path("shippingFee").asString()).isEqualTo("0.00");
        assertThat(summary.path("freeShippingRemaining").asString()).isEqualTo("0.00");
        assertThat(placed(checkout("10.00")).path("shippingFee").asString()).isEqualTo("0.00");
    }

    @Test
    void theSettingsSayWhoChangedThem() {
        ok(change("59.90", "500.00"));

        assertThat(jdbc.sql("""
                        SELECT count(*) FROM shop.store_settings
                        WHERE key LIKE 'shipping.%' AND updated_by = :admin AND updated_at > now() - interval '1 hour'
                        """).param("admin", admin).query(Integer.class).single())
                .isEqualTo(2);
        assertThat(logged())
                .containsExactly("{\"flatFee\": \"49.00\", \"freeThreshold\": \"750.00\"}"
                        + " {\"flatFee\": \"59.90\", \"freeThreshold\": \"500.00\"}");
    }

    /** Only what changed is logged, and nothing if nothing did. */
    @Test
    void theSameValuesChangeNothing() {
        ok(change("49.0", "750"));
        assertThat(logged()).isEmpty();

        ok(change("49.00", "800.00"));
        assertThat(logged()).containsExactly("{\"freeThreshold\": \"750.00\"} {\"freeThreshold\": \"800.00\"}");
    }

    @Test
    void refusesWhatIsNoAmount() {
        assertRefused(change("-0.01", "750.00"), tuple("flatFee", "DecimalMin"));
        assertRefused(change("49.00", "-1"), tuple("freeThreshold", "DecimalMin"));
        assertRefused(change("49.001", "100000.00"), tuple("flatFee", "Digits"), tuple("freeThreshold", "Digits"));
        assertRefused(
                request(HttpMethod.PUT, SETTINGS, adminToken(), "{\"flatFee\":\"\"}"),
                tuple("flatFee", "NotNull"),
                tuple("freeThreshold", "NotNull"));

        assertThat(amounts(ok(change("99999.99", "99999.99")))).isEqualTo("99999.99 from 99999.99");
    }

    private void assertRefused(MvcTestResult result, Tuple... errors) {
        assertFieldErrors(result, errors);
        assertUnchanged();
    }

    // --- criteria 22 and 28 ---

    @ParameterizedTest
    @ValueSource(strings = {"GET", "PUT"})
    void onlyForAdminsWithThePermission(String method) {
        HttpMethod verb = HttpMethod.valueOf(method);
        String body = body("1.00", "2.00");

        assertProblem(request(verb, SETTINGS, null, body), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(request(verb, SETTINGS, token(buyer.id()), body), 403, "AUTH_ACCESS_DENIED");
        assertProblem(request(verb, SETTINGS, token(admin, Permissions.ORDER_MANAGE), body), 403, "AUTH_ACCESS_DENIED");

        assertUnchanged();
    }

    /** The access token still has the permission, the account has not. */
    @Test
    void anOldTokenChangesNothing() {
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", admin)
                .update();
        assertProblem(change("1.00", "2.00"), 403, "AUTH_ACCOUNT_DISABLED");

        admin = newAdmin();
        jdbc.sql("DELETE FROM shop.user_roles WHERE user_id = :id")
                .param("id", admin)
                .update();
        assertProblem(change("1.00", "2.00"), 403, "AUTH_ACCESS_DENIED");

        assertUnchanged();
    }

    /** Also with a token that is no good any more, and without a word about who changed it. */
    @Test
    void theStorefrontReadsItWithoutALogin() {
        assertThat(ok(request(HttpMethod.GET, SHIPPING, "broken", null)))
                .isEqualTo(json.valueToTree(Map.of("flatFee", "49.00", "freeThreshold", "750.00")));
        assertProblem(request(HttpMethod.PUT, SHIPPING, null, body("1.00", "2.00")), 401, "AUTH_UNAUTHENTICATED");
    }

    // --- helpers ---

    private MvcTestResult change(String flatFee, String freeThreshold) {
        return request(HttpMethod.PUT, SETTINGS, adminToken(), body(flatFee, freeThreshold));
    }

    private static String body(String flatFee, String freeThreshold) {
        return """
                {"flatFee":"%s","freeThreshold":"%s"}""".formatted(flatFee, freeThreshold);
    }

    private String adminToken() {
        return token(admin, Permissions.SETTINGS_WRITE);
    }

    /** @param token null for a guest */
    private MvcTestResult request(HttpMethod method, String path, String token, String body) {
        var request = mvc.method(method).uri(path);
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    private JsonNode cart(Buyer who) {
        return ok(call(HttpMethod.GET, "/api/v1/cart", who)).path("summary");
    }

    private static String amounts(JsonNode shipping) {
        return shipping.path("flatFee").asString() + " from "
                + shipping.path("freeThreshold").asString();
    }

    private void assertUnchanged() {
        assertThat(amounts(ok(request(HttpMethod.GET, SHIPPING, null, null)))).isEqualTo("49.00 from 750.00");
        assertThat(logged()).isEmpty();
    }

    /** What this test's admin changed, as "before after". */
    private List<String> logged() {
        return jdbc.sql("""
                        SELECT before::text || ' ' || after::text FROM shop.audit_logs
                        WHERE action = 'SHIPPING_SETTINGS_CHANGED' AND actor_user_id = :admin ORDER BY created_at
                        """).param("admin", admin).query(String.class).list();
    }
}
