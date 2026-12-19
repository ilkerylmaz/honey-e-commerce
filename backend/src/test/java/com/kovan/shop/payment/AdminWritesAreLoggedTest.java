package com.kovan.shop.payment;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.common.domain.Permissions;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.core.type.TypeReference;

/**
 * Acceptance criterion 24 (spec F5 §10): every endpoint with which an admin changes something leaves a log that says who
 * changed what, from which value to which. The endpoints come from the running application, so a new one breaks
 * {@link #everyWriteEndpointHasAScenario} until it is tried out here. Criterion 26 comes along: no log names anybody.
 *
 * <p>Not only about payments. It is in this package because only the helpers here can pay for an order.
 */
class AdminWritesAreLoggedTest extends RefundApiTest {

    private static final String ADMIN = "/api/v1/admin";

    private static final Set<RequestMethod> READS =
            Set.of(RequestMethod.GET, RequestMethod.HEAD, RequestMethod.OPTIONS, RequestMethod.TRACE);

    private static final TypeReference<Map<String, Object>> FIELDS = new TypeReference<>() {};

    /** By endpoint: prepares what it needs and ends with its request, which goes through {@link #assertLogged}. */
    private static final Map<String, Consumer<AdminWritesAreLoggedTest>> SCENARIOS = Map.ofEntries(
            entry("POST /categories", AdminWritesAreLoggedTest::createCategory),
            entry("PUT /categories/{id}", AdminWritesAreLoggedTest::updateCategory),
            entry("DELETE /categories/{id}", AdminWritesAreLoggedTest::deleteCategory),
            entry("POST /products", AdminWritesAreLoggedTest::createProduct),
            entry("PUT /products/{id}", AdminWritesAreLoggedTest::updateProduct),
            entry("PATCH /products/{id}/active", AdminWritesAreLoggedTest::deactivateProduct),
            entry("POST /products/{productId}/variants", AdminWritesAreLoggedTest::createVariant),
            entry("PUT /variants/{id}", AdminWritesAreLoggedTest::updateVariant),
            entry("PUT /variants/{id}/stock", AdminWritesAreLoggedTest::changeStock),
            entry("POST /products/{productId}/images", AdminWritesAreLoggedTest::addImage),
            entry("PUT /products/{productId}/images/order", AdminWritesAreLoggedTest::reorderImages),
            entry("PATCH /images/{id}", AdminWritesAreLoggedTest::updateImage),
            entry("DELETE /images/{id}", AdminWritesAreLoggedTest::deleteImage),
            entry("POST /users/{id}/ban", AdminWritesAreLoggedTest::banUser),
            entry("DELETE /users/{id}/ban", AdminWritesAreLoggedTest::unbanUser),
            entry("PUT /users/{id}/admin-role", AdminWritesAreLoggedTest::grantAdminRole),
            entry("DELETE /users/{id}/admin-role", AdminWritesAreLoggedTest::revokeAdminRole),
            entry("POST /orders/{number}/preparation", AdminWritesAreLoggedTest::prepareOrder),
            entry("POST /orders/{number}/shipment", AdminWritesAreLoggedTest::shipOrder),
            entry("PUT /orders/{number}/shipment", AdminWritesAreLoggedTest::correctShipment),
            entry("POST /orders/{number}/delivery", AdminWritesAreLoggedTest::deliverOrder),
            entry("POST /orders/{number}/cancellation", AdminWritesAreLoggedTest::cancelOrder),
            entry("POST /orders/{number}/refund", AdminWritesAreLoggedTest::refundOrder),
            entry("POST /orders/{number}/refund/retry", AdminWritesAreLoggedTest::retryRefund),
            entry("POST /orders/{number}/refund/resolution", AdminWritesAreLoggedTest::resolveRefund),
            entry("PUT /settings/shipping", AdminWritesAreLoggedTest::changeShipping));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    /** The endpoint whose log was checked last. */
    private String logged;

    static Set<String> endpoints() {
        return new TreeSet<>(SCENARIOS.keySet());
    }

    @Test
    void everyWriteEndpointHasAScenario() {
        Set<String> writes = new TreeSet<>();
        mappings.getHandlerMethods()
                .keySet()
                .forEach(mapping -> mapping.getPatternValues().stream()
                        .filter(pattern -> pattern.startsWith(ADMIN))
                        .map(pattern -> pattern.substring(ADMIN.length()))
                        .forEach(path -> {
                            Set<RequestMethod> methods =
                                    mapping.getMethodsCondition().getMethods();
                            if (methods.isEmpty()) {
                                writes.add("ANY " + path);
                            }
                            methods.stream()
                                    .filter(method -> !READS.contains(method))
                                    .forEach(method -> writes.add(method + " " + path));
                        }));

        assertThat(writes)
                .as("Admin endpoints that change something; each needs a scenario in this test")
                .isEqualTo(endpoints());
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    void aChangeIsLogged(String endpoint) {
        SCENARIOS.get(endpoint).accept(this);

        assertThat(logged).isEqualTo(endpoint);
    }

    // --- catalog ---

    private void createCategory() {
        assertLogged(
                HttpMethod.POST,
                "/categories",
                categoryBody(CatalogFixtures.uniqueSlug("kat"), 3, null),
                new Change("CATEGORY_CREATED", "CATEGORY", null, Map.of(), Map.of("name", "Kategori")));
    }

    private void updateCategory() {
        assertLogged(
                HttpMethod.PUT,
                "/categories/" + category.id(),
                categoryBody(category.slug(), 7, 0),
                new Change(
                        "CATEGORY_UPDATED", "CATEGORY", category.id(), Map.of("sortOrder", 0), Map.of("sortOrder", 7)));
    }

    private void deleteCategory() {
        assertLogged(
                HttpMethod.DELETE,
                "/categories/" + category.id(),
                null,
                new Change("CATEGORY_DELETED", "CATEGORY", category.id(), Map.of("name", "Kategori"), Map.of()));
    }

    private static String categoryBody(String slug, int sortOrder, Integer version) {
        return """
                {"sortOrder":%d,"isActive":true,%s\
                "translations":{"tr":{"slug":"%s","name":"Kategori","description":"Açıklama"}}}""".formatted(sortOrder, versionField(version), slug);
    }

    private void createProduct() {
        assertLogged(
                HttpMethod.POST,
                "/products",
                productBody(CatalogFixtures.uniqueSlug("urun"), 1, null),
                new Change("PRODUCT_CREATED", "PRODUCT", null, Map.of(), Map.of("name", "Kestane Balı")));
    }

    private void updateProduct() {
        ProductRow product = product("100.00", 5);
        assertLogged(
                HttpMethod.PUT,
                "/products/" + product.id(),
                productBody(product.slug(), 10, 0),
                new Change("PRODUCT_UPDATED", "PRODUCT", product.id(), Map.of("taxRate", 1), Map.of("taxRate", 10)));
    }

    private String productBody(String slug, int taxRate, Integer version) {
        return """
                {"categoryId":"%s","productType":"HONEY","taxRate":%d,"isFeatured":false,%s\
                "translations":{"tr":{"slug":"%s","name":"Kestane Balı"}}}""".formatted(category.id(), taxRate, versionField(version), slug);
    }

    private static String versionField(Integer version) {
        return version == null ? "" : "\"version\":" + version + ",";
    }

    private void deactivateProduct() {
        UUID product = product("100.00", 5).id();
        assertLogged(
                HttpMethod.PATCH,
                "/products/" + product + "/active",
                "{\"isActive\":false,\"version\":0}",
                new Change(
                        "PRODUCT_DEACTIVATED",
                        "PRODUCT",
                        product,
                        Map.of("isActive", true),
                        Map.of("isActive", false)));
    }

    private void createVariant() {
        UUID product = product("100.00", 5).id();
        assertLogged(
                HttpMethod.POST,
                "/products/" + product + "/variants",
                "{\"sku\":\"%s\",\"weightGrams\":850,\"price\":\"349.90\",\"stockQuantity\":10}"
                        .formatted(CatalogFixtures.uniqueSku()),
                new Change(
                        "VARIANT_CREATED",
                        "VARIANT",
                        null,
                        Map.of(),
                        Map.of("productId", product.toString(), "price", "349.90", "stockQuantity", 10)));
    }

    private void updateVariant() {
        UUID id = variant("100.00", 5);
        assertLogged(
                HttpMethod.PUT,
                "/variants/" + id,
                """
                {"sku":"%s","weightGrams":250,"packaging":"GLASS","price":"120.00","lowStockThreshold":5,\
                "sortOrder":0,"isActive":true,"version":0}""".formatted(CatalogFixtures.uniqueSku()),
                new Change("VARIANT_UPDATED", "VARIANT", id, Map.of("price", "100.00"), Map.of("price", "120.00")));
    }

    private void changeStock() {
        UUID id = variant("100.00", 5);
        assertLogged(
                HttpMethod.PUT,
                "/variants/" + id + "/stock",
                "{\"quantity\":40,\"version\":0}",
                new Change(
                        "VARIANT_STOCK_CHANGED",
                        "VARIANT",
                        id,
                        Map.of("stockQuantity", 5),
                        Map.of("stockQuantity", 40)));
    }

    private void addImage() {
        UUID product = product("100.00", 5).id();
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3, 4};
        Set<UUID> before = logIds();

        MvcTestResult result = mvc.post()
                .uri(ADMIN + "/products/" + product + "/images")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .multipart()
                .file(new MockMultipartFile("file", "a.png", "image/png", png))
                .exchange();

        assertLogged(
                before,
                result,
                new Change("IMAGE_ADDED", "IMAGE", null, Map.of(), Map.of("productId", product.toString())));
    }

    private void reorderImages() {
        UUID product = fixtures.product(category.id()).images(2).create().id();
        List<UUID> images = images(product);
        String first = images.getFirst().toString();
        String second = images.getLast().toString();
        assertLogged(
                HttpMethod.PUT,
                "/products/" + product + "/images/order",
                "{\"imageIds\":[\"%s\",\"%s\"]}".formatted(second, first),
                new Change(
                        "IMAGE_REORDERED",
                        "PRODUCT",
                        product,
                        Map.of("imageIds", List.of(first, second)),
                        Map.of("imageIds", List.of(second, first))));
    }

    private void updateImage() {
        UUID image = images(product("100.00", 5).id()).getFirst();
        assertLogged(
                HttpMethod.PATCH,
                "/images/" + image,
                "{\"altText\":\"Kavanoz\"}",
                new Change(
                        "IMAGE_UPDATED", "IMAGE", image, Map.of("altText", "Görsel 0"), Map.of("altText", "Kavanoz")));
    }

    private void deleteImage() {
        UUID image = images(product("100.00", 5).id()).getFirst();
        assertLogged(
                HttpMethod.DELETE,
                "/images/" + image,
                null,
                new Change("IMAGE_DELETED", "IMAGE", image, Map.of("altText", "Görsel 0"), Map.of()));
    }

    private List<UUID> images(UUID product) {
        return jdbc.sql("SELECT id FROM shop.product_images WHERE product_id = :id ORDER BY sort_order")
                .param("id", product)
                .query(UUID.class)
                .list();
    }

    // --- accounts ---

    private void banUser() {
        assertLogged(
                HttpMethod.POST,
                "/users/" + buyer.id() + "/ban",
                REASON,
                new Change("USER_BANNED", "USER", buyer.id(), Map.of("status", "ACTIVE"), Map.of("status", "BANNED")));
    }

    private void unbanUser() {
        banUser();
        assertLogged(
                HttpMethod.DELETE,
                "/users/" + buyer.id() + "/ban",
                null,
                new Change(
                        "USER_UNBANNED", "USER", buyer.id(), Map.of("status", "BANNED"), Map.of("status", "ACTIVE")));
    }

    private void grantAdminRole() {
        assertLogged(
                HttpMethod.PUT,
                "/users/" + buyer.id() + "/admin-role",
                null,
                new Change(
                        "ADMIN_ROLE_GRANTED",
                        "USER",
                        buyer.id(),
                        Map.of("roles", List.of()),
                        Map.of("roles", List.of("ADMIN"))));
    }

    private void revokeAdminRole() {
        UUID other = newAdmin();
        assertLogged(
                HttpMethod.DELETE,
                "/users/" + other + "/admin-role",
                null,
                new Change(
                        "ADMIN_ROLE_REVOKED",
                        "USER",
                        other,
                        Map.of("roles", List.of("ADMIN")),
                        Map.of("roles", List.of("CUSTOMER"))));
    }

    // --- orders ---

    private void prepareOrder() {
        String number = paid(GOOD_CARD);
        assertLogged(number, "preparation", null, moved("ORDER_PREPARING", number, "PAID", "PREPARING"));
    }

    private void shipOrder() {
        String number = paid(GOOD_CARD);
        ok(step(number, "preparation"));
        assertLogged(
                number,
                "shipment",
                "{\"carrier\":\"Kargo\",\"trackingNumber\":\"TR1\"}",
                new Change(
                        "ORDER_SHIPPED",
                        "ORDER",
                        id(number),
                        Map.of("status", "PREPARING"),
                        Map.of("status", "SHIPPED", "carrier", "Kargo", "trackingNumber", "TR1")));
    }

    private void correctShipment() {
        String number = paid(GOOD_CARD);
        ok(step(number, "preparation"));
        ok(asAdmin(admin, HttpMethod.POST, "/" + number + "/shipment", "{\"carrier\":\"Kargo\"}"));
        assertLogged(
                HttpMethod.PUT,
                "/orders/" + number + "/shipment",
                "{\"carrier\":\"Başka Kargo\"}",
                new Change(
                        "ORDER_SHIPMENT_CORRECTED",
                        "ORDER",
                        id(number),
                        Map.of("carrier", "Kargo"),
                        Map.of("carrier", "Başka Kargo")));
    }

    private void deliverOrder() {
        String number = paid(GOOD_CARD);
        ok(step(number, "preparation"));
        ok(asAdmin(admin, HttpMethod.POST, "/" + number + "/shipment", "{}"));
        assertLogged(number, "delivery", null, moved("ORDER_DELIVERED", number, "SHIPPED", "DELIVERED"));
    }

    private void cancelOrder() {
        String number = paid(GOOD_CARD);
        assertLogged(number, "cancellation", REASON, moved("ORDER_CANCELLED", number, "PAID", "CANCELLED"));
    }

    private void refundOrder() {
        String number = delivered(paid(GOOD_CARD));
        assertLogged(
                number,
                "refund",
                "{\"reason\":\"Müşteri vazgeçti\",\"restock\":true}",
                moved("ORDER_REFUNDED", number, "DELIVERED", "REFUNDED"));
    }

    private void retryRefund() {
        String number = withUnclearRefund();
        assertLogged(
                number,
                "refund/retry",
                null,
                new Change("REFUND_RETRIED", "ORDER", id(number), Map.of(), Map.of("refundNo", 1)));
    }

    private void resolveRefund() {
        String number = withUnclearRefund();
        assertLogged(
                number,
                "refund/resolution",
                "{\"outcome\":\"NOT_REFUNDED\"}",
                new Change(
                        "REFUND_RESOLVED",
                        "ORDER",
                        id(number),
                        Map.of("refundStatus", "PENDING"),
                        Map.of("refundStatus", "FAILED", "failureCode", "MARKED_NOT_REFUNDED", "refundNo", 1)));
    }

    private String withUnclearRefund() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(cancellation(number));
        aMinuteLater();
        return number;
    }

    private Change moved(String action, String number, String from, String to) {
        return new Change(action, "ORDER", id(number), Map.of("status", from), Map.of("status", to));
    }

    private UUID id(String number) {
        return jdbc.sql("SELECT id FROM shop.orders WHERE order_number = :number")
                .param("number", number)
                .query(UUID.class)
                .single();
    }

    // --- settings ---

    private void changeShipping() {
        try {
            assertLogged(
                    HttpMethod.PUT,
                    "/settings/shipping",
                    "{\"flatFee\":\"59.90\",\"freeThreshold\":\"750.00\"}",
                    new Change(
                            "SHIPPING_SETTINGS_CHANGED",
                            "SHIPPING_SETTINGS",
                            UUID.fromString("00000000-0000-0000-0000-000000000501"),
                            Map.of("flatFee", "49.00"),
                            Map.of("flatFee", "59.90")));
        } finally {
            restoreShippingSettings();
        }
    }

    // --- checks ---

    /**
     * @param entityId null for the one in the answer
     * @param before some of the fields; empty if there must be none
     * @param after like {@code before}
     */
    private record Change(
            String action, String entityType, UUID entityId, Map<String, Object> before, Map<String, Object> after) {}

    private record Log(
            UUID id,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String ip,
            String row) {}

    private void assertLogged(String number, String step, String body, Change change) {
        assertLogged(HttpMethod.POST, "/orders/" + number + "/" + step, body, change);
    }

    private void assertLogged(HttpMethod method, String path, String body, Change change) {
        Set<UUID> before = logIds();
        var request = mvc.method(method).uri(URI.create(ADMIN + path)).header(HttpHeaders.AUTHORIZATION, bearer());
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        assertLogged(before, request.exchange(), change);
    }

    /** @param before the logs there were before the request */
    private void assertLogged(Set<UUID> before, MvcTestResult result, Change change) {
        assertThat(result).hasStatus2xxSuccessful();
        UUID entityId = change.entityId() != null
                ? change.entityId()
                : UUID.fromString(json.readTree(result.getResponse().getContentAsByteArray())
                        .path("id")
                        .asString());

        List<Log> added =
                logs().stream().filter(log -> !before.contains(log.id())).toList();
        assertThat(added)
                .filteredOn(log -> log.action().equals(change.action()))
                .singleElement()
                .satisfies(log -> {
                    assertThat(log.entityType()).isEqualTo(change.entityType());
                    assertThat(log.entityId()).isEqualTo(entityId);
                    assertFields(log.before(), change.before());
                    assertFields(log.after(), change.after());
                });
        assertThat(added).allSatisfy(log -> {
            assertThat(log.ip()).isEqualTo("127.0.0.1");
            assertThat(log.row())
                    .doesNotContain("Ada", "Arı", "@example.com", "5551112233", "Çiçek Sokak", "Müşteri vazgeçti");
        });

        String pattern =
                String.valueOf(result.getRequest().getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        logged = result.getRequest().getMethod() + " " + pattern.substring(ADMIN.length());
    }

    private static void assertFields(Map<String, Object> actual, Map<String, Object> expected) {
        if (expected.isEmpty()) {
            assertThat(actual).isEmpty();
        } else {
            assertThat(actual).containsAllEntriesOf(expected);
        }
    }

    private Set<UUID> logIds() {
        Set<UUID> ids = new HashSet<>();
        logs().forEach(log -> ids.add(log.id()));
        return ids;
    }

    /** Of this test's admin. */
    private List<Log> logs() {
        return jdbc.sql("""
                        SELECT id, action, entity_type, entity_id, before::text AS before, after::text AS after,
                               host(ip) AS ip, to_jsonb(l)::text AS row
                        FROM shop.audit_logs l WHERE actor_user_id = :admin
                        """)
                .param("admin", admin)
                .query((rs, row) -> new Log(
                        rs.getObject("id", UUID.class),
                        rs.getString("action"),
                        rs.getString("entity_type"),
                        rs.getObject("entity_id", UUID.class),
                        json.readValue(rs.getString("before"), FIELDS),
                        json.readValue(rs.getString("after"), FIELDS),
                        rs.getString("ip"),
                        rs.getString("row")))
                .list();
    }

    private String bearer() {
        return "Bearer " + token(admin, Permissions.ALL.toArray(String[]::new));
    }
}
