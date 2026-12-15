package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * The storefront reads (spec F2 §5, §5.1): paging, sorting, filters, visibility of sellable products only, stock
 * status, the category list and the filter values. Acceptance criteria 1–7, 12–15. Every test works in its own
 * categories, because the database is shared.
 */
class StorefrontTest extends CatalogApiTest {

    private final Instant base = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    // --- list, paging, sorting (criterion 1) ---

    @Test
    void listIsPagedFeaturedFirstThenNewest() {
        CategoryRow category = fixtures.category();
        List<String> featured = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            boolean isFeatured = i % 5 == 0;
            ProductRow product = fixtures.product(category.id())
                    .featured(isFeatured)
                    .createdAt(base.minusSeconds(i))
                    .variant(250, "GLASS", "100.00")
                    .create();
            (isFeatured ? featured : others).add(product.slug());
        }
        List<String> expected = new ArrayList<>(featured);
        expected.addAll(others);

        JsonNode first = getOk(PRODUCTS + "?category=" + category.slug());
        assertThat(first.path("content")).hasSize(12);
        assertThat(first.path("page").path("totalElements").asLong()).isEqualTo(30);
        assertThat(first.path("page").path("totalPages").asInt()).isEqualTo(3);
        assertThat(first.path("page").path("size").asInt()).isEqualTo(12);

        List<String> all = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            all.addAll(slugs(getOk(PRODUCTS + "?category=" + category.slug() + "&page=" + page)));
        }
        assertThat(all).containsExactlyElementsOf(expected);
        assertThat(slugs(getOk(PRODUCTS + "?category=" + category.slug() + "&page=3")))
                .isEmpty();
    }

    @Test
    void newestSortIgnoresFeatured() {
        CategoryRow category = fixtures.category();
        String older = fixtures.product(category.id())
                .featured(true)
                .createdAt(base.minusSeconds(60))
                .variant(250, null, "10.00")
                .create()
                .slug();
        String newer = fixtures.product(category.id())
                .createdAt(base)
                .variant(250, null, "10.00")
                .create()
                .slug();

        assertThat(slugs(getOk(PRODUCTS + "?sort=newest&category=" + category.slug())))
                .containsExactly(newer, older);
        assertThat(slugs(getOk(PRODUCTS + "?sort=featured&category=" + category.slug())))
                .containsExactly(older, newer);
    }

    /** Equal creation times are ordered by id, so paging neither repeats nor skips a product. */
    @Test
    void pagingIsStableForEqualCreationTimes() {
        CategoryRow category = fixtures.category();
        Set<String> created = new HashSet<>();
        for (int i = 0; i < 7; i++) {
            created.add(fixtures.product(category.id())
                    .createdAt(base)
                    .variant(250, null, "10.00")
                    .create()
                    .slug());
        }

        List<String> seen = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            seen.addAll(slugs(getOk(PRODUCTS + "?sort=newest&size=2&page=" + page + "&category=" + category.slug())));
        }
        assertThat(seen).hasSize(7).doesNotHaveDuplicates();
        assertThat(seen).containsExactlyInAnyOrderElementsOf(created);
        assertThat(slugs(getOk(PRODUCTS + "?sort=newest&size=7&category=" + category.slug())))
                .containsExactlyElementsOf(seen);
    }

    @Test
    void sizeAndPageAreBounded() {
        assertThat(get(PRODUCTS + "?size=48")).hasStatusOk();
        assertFieldErrors(get(PRODUCTS + "?size=49"), tuple("size", "Max"));
        assertFieldErrors(get(PRODUCTS + "?page=-1"), tuple("page", "Min"));
        assertProblem(get(PRODUCTS + "?type=NECTAR"), 400, "VALIDATION_FAILED");
        assertProblem(get(PRODUCTS + "?packaging=BOX"), 400, "VALIDATION_FAILED");
    }

    @Test
    void relevanceNeedsASearchText() {
        assertFieldErrors(get(PRODUCTS + "?sort=relevance"), tuple("sort", "SORT_REQUIRES_QUERY"));
    }

    // --- filters (criteria 5, 6) ---

    @Test
    void filtersAreOredWithinAndAndedAcross() {
        CategoryRow category = fixtures.category();
        String honeyGlass = fixtures.product(category.id())
                .type("HONEY")
                .variant(250, "GLASS", "10.00")
                .create()
                .slug();
        String pollenGlass = fixtures.product(category.id())
                .type("POLLEN")
                .variant(100, "GLASS", "10.00")
                .variant(200, "TIN", "15.00")
                .create()
                .slug();
        String pollenTin = fixtures.product(category.id())
                .type("POLLEN")
                .variant(100, "TIN", "10.00")
                .create()
                .slug();
        String propolisGlass = fixtures.product(category.id())
                .type("PROPOLIS")
                .variant(new Variant(null, 20, "GLASS", "10.00", null, 5, 5, true, 0))
                .create()
                .slug();
        String inCategory = "&category=" + category.slug();

        assertThat(slugs(getOk(PRODUCTS + "?type=HONEY&type=POLLEN&packaging=GLASS" + inCategory)))
                .containsExactlyInAnyOrder(honeyGlass, pollenGlass);
        assertThat(slugs(getOk(PRODUCTS + "?type=HONEY,POLLEN" + inCategory)))
                .containsExactlyInAnyOrder(honeyGlass, pollenGlass, pollenTin);
        assertThat(slugs(getOk(PRODUCTS + "?packaging=GLASS&packaging=TIN" + inCategory)))
                .containsExactlyInAnyOrder(honeyGlass, pollenGlass, pollenTin, propolisGlass);
        assertThat(slugs(getOk(PRODUCTS + "?weight=100&weight=250" + inCategory)))
                .containsExactlyInAnyOrder(honeyGlass, pollenGlass, pollenTin);
        assertThat(slugs(getOk(PRODUCTS + "?weight=999" + inCategory))).isEmpty();
    }

    @Test
    void weightAndPackagingMustHoldForTheSameActiveVariant() {
        CategoryRow category = fixtures.category();
        String product = fixtures.product(category.id())
                .variant(250, "GLASS", "100.00")
                .variant(1000, "TIN", "300.00")
                .variant(new Variant(500, null, "GLASS", "150.00", null, 10, 5, false, 2))
                .create()
                .slug();
        String inCategory = "&category=" + category.slug();

        assertThat(slugs(getOk(PRODUCTS + "?weight=1000&packaging=GLASS" + inCategory)))
                .isEmpty();
        assertThat(slugs(getOk(PRODUCTS + "?weight=1000" + inCategory))).containsExactly(product);
        assertThat(slugs(getOk(PRODUCTS + "?weight=250&packaging=GLASS" + inCategory)))
                .containsExactly(product);
        // An inactive variant does not count.
        assertThat(slugs(getOk(PRODUCTS + "?weight=500" + inCategory))).isEmpty();
    }

    @Test
    void productFactsAndFeaturedFilter() {
        CategoryRow category = fixtures.category();
        String rize2025 = fixtures.product(category.id())
                .origin("Rize")
                .harvestYear(2025)
                .featured(true)
                .variant(250, null, "10.00")
                .create()
                .slug();
        String rize2024 = fixtures.product(category.id())
                .origin("Rize")
                .harvestYear(2024)
                .variant(250, null, "10.00")
                .create()
                .slug();
        String ege = fixtures.product(category.id())
                .origin("Ege")
                .harvestYear(2025)
                .variant(250, null, "10.00")
                .create()
                .slug();
        String inCategory = "&category=" + category.slug();

        assertThat(slugs(getOk(PRODUCTS + "?origin=Rize" + inCategory))).containsExactlyInAnyOrder(rize2025, rize2024);
        assertThat(slugs(getOk(PRODUCTS + "?origin=Rize&origin=Ege&harvestYear=2025" + inCategory)))
                .containsExactlyInAnyOrder(rize2025, ege);
        assertThat(slugs(getOk(PRODUCTS + "?featured=true" + inCategory))).containsExactly(rize2025);
        assertThat(slugs(getOk(PRODUCTS + "?featured=false" + inCategory)))
                .containsExactlyInAnyOrder(rize2025, rize2024, ege);
    }

    @Test
    void unknownOrInactiveCategoryIsNotFound() {
        assertProblem(get(PRODUCTS + "?category=" + CatalogFixtures.uniqueSlug("yok")), 404, "RESOURCE_NOT_FOUND");
        CategoryRow inactive = fixtures.category(false, 0, "Pasif");
        assertProblem(get(PRODUCTS + "?category=" + inactive.slug()), 404, "RESOURCE_NOT_FOUND");
        assertProblem(get(PRODUCTS + "/filters?category=" + inactive.slug()), 404, "RESOURCE_NOT_FOUND");
    }

    // --- visibility (criteria 2-4, 13) ---

    @Test
    void onlySellableProductsAreVisible() {
        CategoryRow category = fixtures.category();
        String sellable = fixtures.product(category.id())
                .variant(250, null, "10.00")
                .create()
                .slug();
        String inactive = fixtures.product(category.id())
                .active(false)
                .variant(250, null, "10.00")
                .create()
                .slug();
        String noActiveVariant = fixtures.product(category.id())
                .variant(new Variant(250, null, null, "10.00", null, 10, 5, false, 0))
                .create()
                .slug();
        String noVariant = fixtures.product(category.id()).create().slug();
        String soldOut = fixtures.product(category.id())
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 0, 5, true, 1))
                .create()
                .slug();

        JsonNode page = getOk(PRODUCTS + "?category=" + category.slug());
        assertThat(slugs(page)).containsExactlyInAnyOrder(sellable, soldOut);
        assertThat(page.path("page").path("totalElements").asLong()).isEqualTo(2);
        for (JsonNode item : page.path("content")) {
            String expected = item.path("slug").asString().equals(soldOut) ? "OUT_OF_STOCK" : "IN_STOCK";
            assertThat(item.path("stockStatus").asString()).isEqualTo(expected);
        }
        for (String hidden : List.of(inactive, noActiveVariant, noVariant)) {
            assertProblem(get(PRODUCTS + "/" + hidden), 404, "RESOURCE_NOT_FOUND");
        }
        assertThat(get(PRODUCTS + "/" + soldOut)).hasStatusOk();
    }

    @Test
    void productsOfAnInactiveCategoryDisappear() {
        CategoryRow category = fixtures.category();
        String product = fixtures.product(category.id())
                .variant(250, null, "10.00")
                .create()
                .slug();
        assertThat(get(PRODUCTS + "/" + product)).hasStatusOk();

        fixtures.setCategoryActive(category.id(), false);

        assertProblem(get(PRODUCTS + "/" + product), 404, "RESOURCE_NOT_FOUND");
        assertProblem(get(PRODUCTS + "?category=" + category.slug()), 404, "RESOURCE_NOT_FOUND");
        assertThat(getOk(CATEGORIES).findValuesAsString("slug")).doesNotContain(category.slug());
    }

    /**
     * The sellable rule holds without a category filter too: the unfiltered list, search and the filter values of all
     * categories leave out a product whose category is inactive.
     */
    @Test
    void inactiveCategoryHidesItsProductsEverywhere() {
        String token = "zqv" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String shownOrigin = "Acik-" + token;
        String hiddenOrigin = "Gizli-" + token;
        Instant future = base.plus(3650, ChronoUnit.DAYS);
        CategoryRow active = fixtures.category();
        CategoryRow inactive = fixtures.category(false, 0, "Pasif");
        // Both would head the default (featured, newest) list.
        String shown = fixtures.product(active.id())
                .name("Bal " + token)
                .origin(shownOrigin)
                .featured(true)
                .createdAt(future.minusSeconds(1))
                .variant(250, null, "10.00")
                .create()
                .slug();
        String hidden = fixtures.product(inactive.id())
                .name("Bal " + token)
                .origin(hiddenOrigin)
                .featured(true)
                .createdAt(future)
                .variant(250, null, "10.00")
                .create()
                .slug();

        List<String> list = slugs(getOk(PRODUCTS + "?size=48"));
        assertThat(list).contains(shown).doesNotContain(hidden);
        assertThat(slugs(getOk(PRODUCTS + "?q=" + token))).containsExactly(shown);
        assertThat(getOk(PRODUCTS + "/filters").path("origins").valueStream().map(JsonNode::asString))
                .contains(shownOrigin)
                .doesNotContain(hiddenOrigin);
    }

    // --- product page, stock status, JSON shape (criteria 12, 14, 15) ---

    /** Inactive variants count for nothing: not as a second variant, not as stock. */
    @Test
    void inactiveVariantsDoNotCountForTheSummary() {
        CategoryRow category = fixtures.category();
        ProductRow single = fixtures.product(category.id())
                .createdAt(base)
                .variant(new Variant(250, null, null, "10.00", null, 10, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 10, 5, false, 1))
                .create();
        ProductRow soldOut = fixtures.product(category.id())
                .createdAt(base.minusSeconds(1))
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 0, 5, true, 1))
                .variant(new Variant(1000, null, null, "30.00", null, 50, 5, false, 2))
                .create();

        JsonNode content =
                getOk(PRODUCTS + "?sort=newest&category=" + category.slug()).path("content");
        assertThat(slugs(getOk(PRODUCTS + "?sort=newest&category=" + category.slug())))
                .containsExactly(single.slug(), soldOut.slug());
        assertThat(content.get(0).path("hasMultipleVariants").asBoolean()).isFalse();
        assertThat(content.get(0).path("singleVariantId").asString())
                .isEqualTo(single.variantIds().getFirst().toString());
        assertThat(content.get(0).path("stockStatus").asString()).isEqualTo("IN_STOCK");
        assertThat(content.get(1).path("hasMultipleVariants").asBoolean()).isTrue();
        assertThat(content.get(1).path("singleVariantId").isNull()).isTrue();
        assertThat(content.get(1).path("stockStatus").asString()).isEqualTo("OUT_OF_STOCK");

        JsonNode singleDetail = getOk(PRODUCTS + "/" + single.slug());
        assertThat(singleDetail.path("hasMultipleVariants").asBoolean()).isFalse();
        assertThat(singleDetail.path("variants")).hasSize(1);
        JsonNode soldOutDetail = getOk(PRODUCTS + "/" + soldOut.slug());
        assertThat(soldOutDetail.path("stockStatus").asString()).isEqualTo("OUT_OF_STOCK");
        assertThat(soldOutDetail.path("variants").findValuesAsString("stockStatus"))
                .containsExactly("OUT_OF_STOCK", "OUT_OF_STOCK");
    }

    @Test
    void productPageShowsActiveVariantsImagesAndBreadcrumb() {
        CategoryRow category = fixtures.category(true, 0, "Çiçek Balları");
        ProductRow product = fixtures.product(category.id())
                .name("Yayla Balı")
                .texts("Kısa", "**Uzun** açıklama")
                .origin("Erzurum")
                .harvestYear(2025)
                .images(3)
                .variant(new Variant(500, null, "GLASS", "599.90", "649.90", 100, 5, true, 1))
                .variant(new Variant(250, null, "GLASS", "349.9", "400.00", 6, 5, true, 0))
                .variant(new Variant(100, null, "GLASS", "99.00", null, 50, 5, false, 2))
                .create();

        JsonNode detail = getOk(PRODUCTS + "/" + product.slug());

        assertThat(detail.path("name").asString()).isEqualTo("Yayla Balı");
        assertThat(detail.path("description").asString()).isEqualTo("**Uzun** açıklama");
        assertThat(detail.path("originRegion").asString()).isEqualTo("Erzurum");
        assertThat(detail.path("harvestYear").asInt()).isEqualTo(2025);
        assertThat(detail.path("storageInfo").isNull()).isTrue();
        assertThat(detail.path("category").path("slug").asString()).isEqualTo(category.slug());
        assertThat(detail.path("category").path("name").asString()).isEqualTo("Çiçek Balları");
        // The cheapest active variant; the inactive 99.00 one does not count. Money is a two-decimal string.
        assertThat(detail.path("priceFrom").isString()).isTrue();
        assertThat(detail.path("priceFrom").asString()).isEqualTo("349.90");
        assertThat(detail.path("compareAtPriceFrom").asString()).isEqualTo("400.00");
        assertThat(detail.path("hasMultipleVariants").asBoolean()).isTrue();
        assertThat(detail.path("stockStatus").asString()).isEqualTo("IN_STOCK");
        assertThat(detail.path("variants").findValuesAsString("price")).containsExactly("349.90", "599.90");
        assertThat(detail.path("variants").get(0).path("stockStatus").asString())
                .isEqualTo("IN_STOCK");
        assertThat(detail.path("images")).hasSize(3);
        assertThat(detail.path("images").findValuesAsString("altText"))
                .containsExactly("Görsel 0", "Görsel 1", "Görsel 2");
        assertThat(detail.path("images").get(0).path("url").asString()).startsWith(InMemoryFileStorage.BASE_URL);
        assertThat(detail.path("coverImage").path("url").asString())
                .isEqualTo(detail.path("images").get(0).path("url").asString());
    }

    /** Spec §5.1: 0 is OUT_OF_STOCK, up to the threshold LOW_STOCK, above it IN_STOCK; quantities never leave. */
    @Test
    void variantStockStatusAndNoStockDetails() {
        CategoryRow category = fixtures.category();
        ProductRow product = fixtures.product(category.id())
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .variant(new Variant(500, null, null, "20.00", null, 5, 5, true, 1))
                .variant(new Variant(1000, null, null, "30.00", null, 6, 5, true, 2))
                .create();

        JsonNode detail = getOk(PRODUCTS + "/" + product.slug());

        assertThat(detail.path("variants").findValuesAsString("stockStatus"))
                .containsExactly("OUT_OF_STOCK", "LOW_STOCK", "IN_STOCK");
        assertThat(detail.path("stockStatus").asString()).isEqualTo("IN_STOCK");
        for (String key : List.of("stockQuantity", "taxRate", "lowStockThreshold")) {
            assertThat(detail.findValue(key)).as(key).isNull();
        }
        JsonNode summary =
                getOk(PRODUCTS + "?category=" + category.slug()).path("content").get(0);
        assertThat(summary.propertyNames())
                .containsExactlyInAnyOrder(
                        "id",
                        "slug",
                        "name",
                        "shortDescription",
                        "productType",
                        "category",
                        "coverImage",
                        "priceFrom",
                        "compareAtPriceFrom",
                        "hasMultipleVariants",
                        "singleVariantId",
                        "stockStatus",
                        "isFeatured");
        assertThat(detail.path("variants").get(0).propertyNames())
                .containsExactlyInAnyOrder(
                        "id", "sku", "weightGrams", "volumeMl", "packaging", "price", "compareAtPrice", "stockStatus");
    }

    @Test
    void summaryHasCheapestPriceCoverAndVariantCount() {
        CategoryRow category = fixtures.category();
        fixtures.product(category.id())
                .images(2)
                .variant(new Variant(250, null, null, "120.00", "150.00", 10, 5, true, 0))
                .variant(new Variant(500, null, null, "80.50", null, 10, 5, true, 1))
                .create();
        fixtures.product(category.id())
                .createdAt(base.minusSeconds(10))
                .variant(250, null, "50.00")
                .create();

        JsonNode content =
                getOk(PRODUCTS + "?sort=newest&category=" + category.slug()).path("content");

        JsonNode first = content.get(0);
        assertThat(first.path("priceFrom").asString()).isEqualTo("80.50");
        assertThat(first.path("compareAtPriceFrom").isNull()).isTrue();
        assertThat(first.path("hasMultipleVariants").asBoolean()).isTrue();
        assertThat(first.path("coverImage").path("altText").asString()).isEqualTo("Görsel 0");
        assertThat(first.path("category").path("slug").asString()).isEqualTo(category.slug());
        JsonNode second = content.get(1);
        assertThat(second.path("hasMultipleVariants").asBoolean()).isFalse();
        assertThat(second.path("coverImage").isNull()).isTrue();
    }

    // --- categories and filter values (criterion 7) ---

    @Test
    void categoriesCountSellableProductsInOrder() {
        CategoryRow first = fixtures.category(true, -20, "Önce");
        CategoryRow second = fixtures.category(true, -10, "Sonra");
        CategoryRow inactive = fixtures.category(false, -30, "Pasif");
        fixtures.product(first.id()).variant(250, null, "10.00").create();
        fixtures.product(first.id()).variant(250, null, "10.00").create();
        fixtures.product(first.id()).active(false).variant(250, null, "10.00").create();
        fixtures.product(first.id()).create();

        JsonNode categories = getOk(CATEGORIES);

        List<String> slugs = categories.findValuesAsString("slug");
        assertThat(slugs).doesNotContain(inactive.slug());
        assertThat(slugs.indexOf(first.slug())).isLessThan(slugs.indexOf(second.slug()));
        for (JsonNode category : categories) {
            if (category.path("slug").asString().equals(first.slug())) {
                assertThat(category.path("productCount").asLong()).isEqualTo(2);
                assertThat(category.path("name").asString()).isEqualTo("Önce");
                assertThat(category.path("description").asString()).isEqualTo("Açıklama");
            }
            if (category.path("slug").asString().equals(second.slug())) {
                assertThat(category.path("productCount").asLong()).isZero();
            }
        }
    }

    @Test
    void filterValuesComeFromSellableProductsOnly() {
        CategoryRow category = fixtures.category();
        fixtures.product(category.id())
                .type("HONEY")
                .origin("Rize")
                .harvestYear(2025)
                .variant(1000, "TIN", "10.00")
                .variant(250, "GLASS", "10.00")
                .variant(new Variant(750, null, "COMB", "10.00", null, 10, 5, false, 2))
                .create();
        fixtures.product(category.id())
                .type("POLLEN")
                .origin("Ege")
                .harvestYear(2024)
                .variant(100, "PLASTIC", "10.00")
                .create();
        // Not sellable: its values must not show.
        fixtures.product(category.id())
                .type("PROPOLIS")
                .origin("Muğla")
                .harvestYear(2020)
                .active(false)
                .variant(30, "OTHER", "10.00")
                .create();

        JsonNode all = getOk(PRODUCTS + "/filters?category=" + category.slug());
        assertThat(all.path("types").valueStream().map(JsonNode::asString)).containsExactly("HONEY", "POLLEN");
        assertThat(all.path("weights").valueStream().map(JsonNode::asInt)).containsExactly(100, 250, 1000);
        assertThat(all.path("packagings").valueStream().map(JsonNode::asString))
                .containsExactly("GLASS", "TIN", "PLASTIC");
        assertThat(all.path("origins").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrder("Ege", "Rize");
        assertThat(all.path("harvestYears").valueStream().map(JsonNode::asInt)).containsExactly(2024, 2025);

        // The selected type narrows the other values, not the types.
        JsonNode pollen = getOk(PRODUCTS + "/filters?type=POLLEN&category=" + category.slug());
        assertThat(pollen.path("types").valueStream().map(JsonNode::asString)).containsExactly("HONEY", "POLLEN");
        assertThat(pollen.path("weights").valueStream().map(JsonNode::asInt)).containsExactly(100);
        assertThat(pollen.path("packagings").valueStream().map(JsonNode::asString))
                .containsExactly("PLASTIC");
        assertThat(pollen.path("origins").valueStream().map(JsonNode::asString)).containsExactly("Ege");
        assertThat(pollen.path("harvestYears").valueStream().map(JsonNode::asInt))
                .containsExactly(2024);

        assertThat(get(PRODUCTS + "/filters")).hasStatusOk();
    }
}
