package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * Spec F2 rules that the 2.3 tests left implicit, written in 2.8 from the spec: the weight filter is about weight only
 * (§3 "volume_ml", §5.1 "Filtreler"), filter values hold no empty entries (§5), the default sort is stable for equal
 * creation times (§5.1 "featured sıralaması"), the bounds of the search text (§5.1 step 1) and the version every admin
 * update must carry (§3 "Eşzamanlı düzenleme", §6).
 */
class StorefrontRulesTest extends CatalogApiTest {

    private final Instant base = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    /** A variant sold by volume (propolis drops) is not a weight: weight=20 does not find 20 ml. */
    @Test
    void weightFilterAndValuesIgnoreVolumes() {
        CategoryRow category = fixtures.category();
        String drops = fixtures.product(category.id())
                .type("PROPOLIS")
                .variant(new Variant(null, 20, "GLASS", "150.00", null, 10, 5, true, 0))
                .create()
                .slug();
        String honey = fixtures.product(category.id())
                .variant(250, "GLASS", "100.00")
                .create()
                .slug();
        String inCategory = "&category=" + category.slug();

        assertThat(slugs(getOk(PRODUCTS + "?weight=20" + inCategory))).isEmpty();
        assertThat(slugs(getOk(PRODUCTS + "?weight=250" + inCategory))).containsExactly(honey);
        assertThat(slugs(getOk(PRODUCTS + "?packaging=GLASS" + inCategory))).containsExactlyInAnyOrder(drops, honey);
        JsonNode values = getOk(PRODUCTS + "/filters?category=" + category.slug());
        assertThat(values.path("weights").valueStream().map(JsonNode::asInt)).containsExactly(250);
        assertThat(values.path("types").valueStream().map(JsonNode::asString)).containsExactly("HONEY", "PROPOLIS");
    }

    /** Products without origin, harvest year or packaging add no empty value to the filters. */
    @Test
    void missingFactsAreNoFilterValues() {
        CategoryRow category = fixtures.category();
        fixtures.product(category.id()).variant(250, null, "10.00").create();
        fixtures.product(category.id())
                .origin("Rize")
                .harvestYear(2025)
                .variant(500, "TIN", "10.00")
                .create();

        JsonNode values = getOk(PRODUCTS + "/filters?category=" + category.slug());

        for (String key : List.of("types", "weights", "packagings", "origins", "harvestYears")) {
            assertThat(values.path(key).isArray()).as(key).isTrue();
            values.path(key).forEach(value -> assertThat(value.isNull()).as(key).isFalse());
        }
        assertThat(values.path("origins").valueStream().map(JsonNode::asString)).containsExactly("Rize");
        assertThat(values.path("harvestYears").valueStream().map(JsonNode::asInt))
                .containsExactly(2025);
        assertThat(values.path("packagings").valueStream().map(JsonNode::asString))
                .containsExactly("TIN");
        assertThat(values.path("weights").valueStream().map(JsonNode::asInt)).containsExactly(250, 500);
    }

    /** §5.1: featured first, then newest, then id; paging with the default sort neither repeats nor skips. */
    @Test
    void defaultSortIsStableForEqualCreationTimes() {
        CategoryRow category = fixtures.category();
        Set<String> featured = new HashSet<>();
        Set<String> all = new HashSet<>();
        for (int i = 0; i < 7; i++) {
            String slug = fixtures.product(category.id())
                    .featured(i % 3 == 0)
                    .createdAt(base)
                    .variant(250, null, "10.00")
                    .create()
                    .slug();
            all.add(slug);
            if (i % 3 == 0) {
                featured.add(slug);
            }
        }

        List<String> seen = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            seen.addAll(slugs(getOk(PRODUCTS + "?size=2&page=" + page + "&category=" + category.slug())));
        }

        assertThat(seen).hasSize(7).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(all);
        assertThat(seen.subList(0, 3)).containsExactlyInAnyOrderElementsOf(featured);
        assertThat(slugs(getOk(PRODUCTS + "?sort=featured&size=7&category=" + category.slug())))
                .containsExactlyElementsOf(seen);
    }

    /** §5.1 step 1: 2 to 100 characters after trimming. */
    @Test
    void searchTextBoundsAreInclusive() {
        CategoryRow category = fixtures.category();

        assertThat(search("ab", category)).hasStatusOk();
        assertThat(search("a".repeat(100), category)).hasStatusOk();
        assertThat(search("  " + "a".repeat(100) + "  ", category)).hasStatusOk();
        assertFieldErrors(search("a".repeat(101), category), tuple("q", "Size"));
        assertFieldErrors(search("   ", category), tuple("q", "Size"));
    }

    /** §6: every admin update carries the version it read. */
    @Test
    void adminUpdatesNeedAVersion() {
        UUID categoryId = createCategory();
        JsonNode product = body(adminPost(
                "/products",
                productBody(
                        categoryId,
                        CatalogFixtures.uniqueSlug("urun"),
                        "Bal",
                        variantBody(CatalogFixtures.uniqueSku(), 250, null, "10.00"))));
        String productId = product.path("id").asString();
        JsonNode variant = product.path("variants").get(0);

        assertFieldErrors(
                adminPut("/products/" + productId, """
                        {"categoryId":"%s","productType":"HONEY","taxRate":1,"isFeatured":false,\
                        "translations":{"tr":{"slug":"%s","name":"Bal"}}}""".formatted(categoryId, CatalogFixtures.uniqueSlug("urun"))),
                tuple("version", "NotNull"));
        assertFieldErrors(adminPatch("/products/" + productId + "/active", """
                        {"isActive":true}"""), tuple("version", "NotNull"));
        assertFieldErrors(
                adminPut("/variants/" + variant.path("id").asString(), """
                        {"sku":"%s","weightGrams":250,"price":"10.00","lowStockThreshold":5,"sortOrder":0,\
                        "isActive":true}""".formatted(
                                variant.path("sku").asString())),
                tuple("version", "NotNull"));
        // Nothing was written.
        JsonNode unchanged = body(adminGet("/products/" + productId));
        assertThat(unchanged.path("version").asLong()).isZero();
        assertThat(unchanged.path("isActive").asBoolean()).isFalse();
    }

    private MvcTestResult search(String query, CategoryRow category) {
        return mvc.get()
                .uri(PRODUCTS + "?category=" + category.slug())
                .param("q", query)
                .exchange();
    }
}
