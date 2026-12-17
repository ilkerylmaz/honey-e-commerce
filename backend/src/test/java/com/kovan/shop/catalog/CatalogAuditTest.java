package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Catalog changes made through the admin API reach the audit log (spec F5 §5.5). */
class CatalogAuditTest extends CatalogApiTest {

    private record Log(
            String action,
            String entityType,
            String entityId,
            String label,
            String ip,
            JsonNode before,
            JsonNode after) {}

    /** What this test's admin did, in order. */
    private List<Log> logs() {
        return jdbc.sql("""
                        SELECT action, entity_type, entity_id, entity_label, host(ip) AS ip, before::text AS before,
                               after::text AS after
                        FROM shop.audit_logs WHERE actor_user_id = :admin ORDER BY created_at, action
                        """)
                .param("admin", adminId)
                .query((rs, row) -> new Log(
                        rs.getString("action"),
                        rs.getString("entity_type"),
                        rs.getString("entity_id"),
                        rs.getString("entity_label"),
                        rs.getString("ip"),
                        json.readTree(rs.getString("before")),
                        json.readTree(rs.getString("after"))))
                .list();
    }

    private Log last(String action) {
        return logs().stream()
                .filter(log -> log.action().equals(action))
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    private JsonNode createProduct(String slug, String sku) {
        MvcTestResult created = adminPost(
                "/products",
                productBody(createCategory(), slug, "Kestane Balı", variantBody(sku, 850, "GLASS", "349.9")));
        assertThat(created).hasStatus(201);
        return body(created);
    }

    @Test
    void aStockChangeShowsWhoWhatAndFromWhereToWhere() {
        String sku = CatalogFixtures.uniqueSku();
        JsonNode variant = createProduct(CatalogFixtures.uniqueSlug("urun"), sku)
                .path("variants")
                .get(0);
        String id = variant.path("id").asString();

        assertThat(adminPut("/variants/" + id + "/stock", """
                {"quantity":40,"version":0}""")).hasStatusOk();

        Log log = last("VARIANT_STOCK_CHANGED");
        assertThat(log.entityType()).isEqualTo("VARIANT");
        assertThat(log.entityId()).isEqualTo(id);
        assertThat(log.label()).isEqualTo(sku + " · Kestane Balı");
        assertThat(log.ip()).isEqualTo("127.0.0.1");
        assertThat(log.before()).isEqualTo(json.readTree("{\"stockQuantity\":10}"));
        assertThat(log.after()).isEqualTo(json.readTree("{\"stockQuantity\":40}"));
        // The stock a variant starts with is a change too.
        assertThat(last("VARIANT_CREATED").after().path("stockQuantity").asInt())
                .isEqualTo(10);
    }

    /** The long texts are not part of any list, so only the log can tell that they changed. */
    @Test
    void aChangedDescriptionIsLoggedAndNothingElse() {
        String slug = CatalogFixtures.uniqueSlug("urun");
        JsonNode product = createProduct(slug, CatalogFixtures.uniqueSku());
        String body = """
                {"categoryId":"%s","productType":"HONEY","taxRate":1,"originRegion":"Karadeniz","harvestYear":2025,\
                "isFeatured":false,"translations":{"tr":{"slug":"%s","name":"Kestane Balı","shortDescription":"Kısa",\
                "description":"%s"}},"version":%d}""";
        String path = "/products/" + product.path("id").asString();
        String category = product.path("categoryId").asString();

        assertThat(adminPut(path, body.formatted(category, slug, "Yeni", 0))).hasStatusOk();

        Log log = last("PRODUCT_UPDATED");
        assertThat(log.label()).isEqualTo("Kestane Balı");
        assertThat(log.before()).isEqualTo(json.readTree("{\"description\":\"**Uzun**\"}"));
        assertThat(log.after()).isEqualTo(json.readTree("{\"description\":\"Yeni\"}"));

        // Saved again as it is: no second log.
        long version = body(adminGet(path)).path("version").asLong();
        assertThat(adminPut(path, body.formatted(category, slug, "Yeni", version)))
                .hasStatusOk();
        assertThat(logs())
                .filteredOn(entry -> entry.action().equals("PRODUCT_UPDATED"))
                .hasSize(1);
    }

    @Test
    void aDeletedCategoryKeepsItsNameInTheLog() {
        String id = createCategory().toString();

        assertThat(adminDelete("/categories/" + id)).hasStatus(204);

        Log log = last("CATEGORY_DELETED");
        assertThat(log.entityId()).isEqualTo(id);
        assertThat(log.label()).isEqualTo("Bal");
        assertThat(log.before().path("name").asString()).isEqualTo("Bal");
        assertThat(log.after()).isEmpty();
    }

    @Test
    void aRefusedRequestLeavesNoLog() {
        String id = createCategory().toString();
        fixtures.product(UUID.fromString(id)).active(false).create();

        assertProblem(adminDelete("/categories/" + id), 409, "CATEGORY_NOT_EMPTY");

        assertThat(logs()).extracting(Log::action).containsExactly("CATEGORY_CREATED");
    }
}
