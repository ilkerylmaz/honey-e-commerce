package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Variants and stock (spec F2 §3, §6, §6.1; acceptance criteria 12, 21): SKUs, sizes, versions, stock, events. */
@RecordApplicationEvents
class AdminVariantTest extends CatalogApiTest {

    @Autowired
    private ApplicationEvents events;

    private String productSlug;
    private String productId;

    /** An active product with one 250 g glass variant. */
    @BeforeEach
    void activeProduct() {
        productSlug = CatalogFixtures.uniqueSlug("urun");
        JsonNode product = body(adminPost(
                "/products",
                productBody(
                        createCategory(),
                        productSlug,
                        "Bal",
                        variantBody(CatalogFixtures.uniqueSku(), 250, "GLASS", "100.00"))));
        productId = product.path("id").asString();
        assertThat(adminPatch("/products/" + productId + "/active", """
                {"isActive":true,"version":0}""")).hasStatusOk();
    }

    private static String updateBody(String sku, Integer weightGrams, String packaging, boolean active, long version) {
        return """
                {"sku":"%s","weightGrams":%s,"packaging":%s,"price":"120.00","compareAtPrice":"150.00",\
                "lowStockThreshold":2,"sortOrder":4,"isActive":%s,"version":%d}""".formatted(sku, weightGrams, packaging == null ? "null" : "\"" + packaging + "\"", active, version);
    }

    private JsonNode addVariant(String sku, Integer weightGrams, String packaging) {
        MvcTestResult created =
                adminPost("/products/" + productId + "/variants", variantBody(sku, weightGrams, packaging, "80.00"));
        assertThat(created).hasStatus(201);
        return body(created);
    }

    @Test
    void variantIsAddedActiveWithDefaults() {
        String sku = CatalogFixtures.uniqueSku();
        MvcTestResult created = adminPost("/products/" + productId + "/variants", """
                {"sku":"%s","volumeMl":30,"price":"45"}""".formatted(sku));

        assertThat(created).hasStatus(201);
        JsonNode variant = body(created);
        String id = variant.path("id").asString();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(ADMIN + "/variants/" + id);
        assertThat(variant.path("isActive").asBoolean()).isTrue();
        assertThat(variant.path("stockQuantity").asInt()).isZero();
        assertThat(variant.path("lowStockThreshold").asInt()).isEqualTo(5);
        assertThat(variant.path("stockStatus").asString()).isEqualTo("OUT_OF_STOCK");
        assertThat(variant.path("price").asString()).isEqualTo("45.00");
        assertThat(variant.path("weightGrams").isNull()).isTrue();
        assertThat(variant.path("version").asLong()).isZero();
        assertThat(getOk(PRODUCTS + "/" + productSlug).path("variants")).hasSize(2);

        CatalogAdminAction action = actions().getLast();
        assertThat(action.action()).isEqualTo(Action.VARIANT_CREATED);
        assertThat(action.entityType()).isEqualTo(EntityType.VARIANT);
        assertThat(action.entityId()).isEqualTo(UUID.fromString(id));
        assertThat(action.after())
                .containsEntry("sku", sku)
                .containsEntry("volumeMl", 30)
                .containsEntry("price", "45.00")
                .doesNotContainKey("weightGrams");
    }

    @Test
    void skuAndSizeAreUnique() {
        String sku = CatalogFixtures.uniqueSku();
        JsonNode first = addVariant(sku, 500, null);

        assertProblem(
                adminPost("/products/" + productId + "/variants", variantBody(sku, 1000, null, "1")), 409, "SKU_TAKEN");
        // Same weight, no packaging: empty values count as equal.
        assertProblem(
                adminPost(
                        "/products/" + productId + "/variants",
                        variantBody(CatalogFixtures.uniqueSku(), 500, null, "1")),
                409,
                "VARIANT_DUPLICATE");
        assertProblem(
                adminPost(
                        "/products/" + productId + "/variants",
                        variantBody(CatalogFixtures.uniqueSku(), 250, "GLASS", "1")),
                409,
                "VARIANT_DUPLICATE");
        assertProblem(
                adminPost(
                        "/products/" + UUID.randomUUID() + "/variants",
                        variantBody(CatalogFixtures.uniqueSku(), 250, null, "1")),
                404,
                "RESOURCE_NOT_FOUND");

        JsonNode second = addVariant(CatalogFixtures.uniqueSku(), 1000, "TIN");
        String secondId = second.path("id").asString();
        assertProblem(adminPut("/variants/" + secondId, updateBody(sku, 1000, "TIN", true, 0)), 409, "SKU_TAKEN");
        assertProblem(
                adminPut("/variants/" + secondId, updateBody(second.path("sku").asString(), 500, null, true, 0)),
                409,
                "VARIANT_DUPLICATE");
        // Keeping its own SKU and size is fine.
        assertThat(adminPut("/variants/" + first.path("id").asString(), updateBody(sku, 500, null, true, 0)))
                .hasStatusOk();
    }

    @Test
    void updateChangesEverythingButStockWithTheCurrentVersion() {
        JsonNode variant = addVariant(CatalogFixtures.uniqueSku(), 500, null);
        String id = variant.path("id").asString();
        String newSku = CatalogFixtures.uniqueSku();

        MvcTestResult updated = adminPut("/variants/" + id, updateBody(newSku, 750, "COMB", true, 0));

        assertThat(updated).hasStatusOk();
        JsonNode body = body(updated);
        assertThat(body.path("sku").asString()).isEqualTo(newSku);
        assertThat(body.path("packaging").asString()).isEqualTo("COMB");
        assertThat(body.path("price").asString()).isEqualTo("120.00");
        assertThat(body.path("compareAtPrice").asString()).isEqualTo("150.00");
        assertThat(body.path("stockQuantity").asInt()).isEqualTo(10);
        assertThat(body.path("lowStockThreshold").asInt()).isEqualTo(2);
        assertThat(body.path("sortOrder").asInt()).isEqualTo(4);
        assertThat(body.path("version").asLong()).isEqualTo(1);
        assertProblem(
                adminPut("/variants/" + id, updateBody(newSku, 750, "COMB", true, 0)), 409, "CONCURRENT_MODIFICATION");
        assertProblem(
                adminPut("/variants/" + UUID.randomUUID(), updateBody(newSku, 750, null, true, 0)),
                404,
                "RESOURCE_NOT_FOUND");

        CatalogAdminAction action = actions().getLast();
        assertThat(action.action()).isEqualTo(Action.VARIANT_UPDATED);
        assertThat(action.before())
                .containsEntry("weightGrams", 500)
                .containsEntry("price", "80.00")
                .doesNotContainKey("packaging");
        assertThat(action.after())
                .containsEntry("sku", newSku)
                .containsEntry("packaging", "COMB")
                .containsEntry("compareAtPrice", "150.00");
    }

    /** Spec §6.1: allowed, and the product leaves the storefront. */
    @Test
    void deactivatingTheLastActiveVariantHidesTheProduct() {
        JsonNode variant =
                body(adminGet("/products/" + productId)).path("variants").get(0);

        assertThat(adminPut(
                        "/variants/" + variant.path("id").asString(),
                        updateBody(variant.path("sku").asString(), 250, "GLASS", false, 0)))
                .hasStatusOk();

        assertProblem(get(PRODUCTS + "/" + productSlug), 404, "RESOURCE_NOT_FOUND");
        assertThat(body(adminGet("/products/" + productId)).path("isActive").asBoolean())
                .isTrue();
    }

    /** Criterion 21 and the stock status boundaries through the API (criterion 12). */
    @Test
    void stockIsSetAbsolutelyAndReachesTheStorefront() {
        JsonNode variant = addVariant(CatalogFixtures.uniqueSku(), 500, null);
        String id = variant.path("id").asString();
        assertThat(adminPut("/variants/" + id + "/stock", """
                {"quantity":0,"version":0}""")).hasStatusOk();
        assertThat(publicStatus(id)).isEqualTo("OUT_OF_STOCK");

        MvcTestResult low = adminPut("/variants/" + id + "/stock", """
                {"quantity":3,"version":1}""");
        assertThat(body(low).path("stockStatus").asString()).isEqualTo("LOW_STOCK");
        assertThat(publicStatus(id)).isEqualTo("LOW_STOCK");

        MvcTestResult set = adminPut("/variants/" + id + "/stock", """
                {"quantity":40,"version":2}""");

        assertThat(set).hasStatusOk();
        assertThat(body(set).path("stockQuantity").asInt()).isEqualTo(40);
        assertThat(body(set).path("version").asLong()).isEqualTo(3);
        assertThat(publicStatus(id)).isEqualTo("IN_STOCK");
        CatalogAdminAction action = actions().getLast();
        assertThat(action.action()).isEqualTo(Action.VARIANT_STOCK_CHANGED);
        assertThat(action.entityId()).isEqualTo(UUID.fromString(id));
        assertThat(action.before()).isEqualTo(Map.of("stockQuantity", 3));
        assertThat(action.after()).isEqualTo(Map.of("stockQuantity", 40));

        assertProblem(adminPut("/variants/" + id + "/stock", """
                {"quantity":41,"version":2}"""), 409, "CONCURRENT_MODIFICATION");
        assertFieldErrors(adminPut("/variants/" + id + "/stock", """
                {"quantity":-1,"version":3}"""), tuple("quantity", "Min"));
        assertFieldErrors(adminPut("/variants/" + id + "/stock", """
                {"quantity":1000001,"version":3}"""), tuple("quantity", "Max"));
        assertFieldErrors(adminPut("/variants/" + id + "/stock", """
                {"quantity":1}"""), tuple("version", "NotNull"));
        assertProblem(adminPut("/variants/" + UUID.randomUUID() + "/stock", """
                {"quantity":1,"version":0}"""), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void variantRequestsAreValidated() {
        assertFieldErrors(
                adminPost("/products/" + productId + "/variants", """
                        {"sku":"bal 1","weightGrams":0,"price":"-1","compareAtPrice":"1000000000"}"""),
                tuple("sku", "Pattern"),
                tuple("weightGrams", "Positive"),
                tuple("price", "DecimalMin"),
                tuple("compareAtPrice", "Digits"));
        JsonNode variant =
                body(adminGet("/products/" + productId)).path("variants").get(0);
        assertFieldErrors(
                adminPut("/variants/" + variant.path("id").asString(), """
                        {"sku":"BAL-1","weightGrams":250,"price":"10.00","compareAtPrice":"10.00",\
                        "lowStockThreshold":5,"sortOrder":0,"isActive":true,"version":0}"""),
                tuple("compareAtPrice", "COMPARE_AT_PRICE_NOT_GREATER"));
    }

    private String publicStatus(String variantId) {
        for (JsonNode variant : getOk(PRODUCTS + "/" + productSlug).path("variants")) {
            if (variant.path("id").asString().equals(variantId)) {
                return variant.path("stockStatus").asString();
            }
        }
        throw new AssertionError("variant not in the storefront");
    }

    private List<CatalogAdminAction> actions() {
        return events.stream(CatalogAdminAction.class)
                .filter(action -> action.actorUserId().equals(adminId))
                .toList();
    }
}
