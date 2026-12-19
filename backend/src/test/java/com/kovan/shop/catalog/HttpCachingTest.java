package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.common.domain.Permissions;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** What browsers may keep (spec F6 §5.2, acceptance criteria 4 to 6). */
class HttpCachingTest extends CatalogApiTest {

    private String category;
    private ProductRow product;

    @BeforeEach
    void product() {
        var row = fixtures.category();
        category = row.slug();
        product = fixtures.product(row.id()).variant(250, "GLASS", "100.00").create();
    }

    @Test
    void productsAreCheckedEachTime() {
        for (String uri : List.of(page(), PRODUCTS + "?category=" + category, PRODUCTS + "?q=bal")) {
            assertThat(get(uri)).as(uri).hasStatusOk().hasHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
            assertNotModified(uri);
        }
    }

    @Test
    void categoriesAndFilterValuesAreKeptForAMinute() {
        for (String uri : List.of(CATEGORIES, PRODUCTS + "/filters", PRODUCTS + "/filters?category=" + category)) {
            assertThat(get(uri)).as(uri).hasStatusOk().hasHeader(HttpHeaders.CACHE_CONTROL, "max-age=60, public");
            assertNotModified(uri);
        }
    }

    @Test
    void newPriceIsSeenByTheNextRequest() {
        String list = PRODUCTS + "?category=" + category;
        String pageTag = etag(get(page()));
        String listTag = etag(get(list));

        assertThat(adminPut("/variants/" + product.variantIds().getFirst(), """
                        {"sku":"%s","weightGrams":250,"packaging":"GLASS","price":"120.00","lowStockThreshold":5,\
                        "sortOrder":0,"isActive":true,"version":0}""".formatted(CatalogFixtures.uniqueSku())))
                .hasStatusOk();

        MvcTestResult page = getIfChanged(page(), pageTag);
        assertThat(page).hasStatusOk();
        assertThat(body(page).path("priceFrom").asString()).isEqualTo("120.00");
        assertThat(etag(page)).isNotEqualTo(pageTag);
        MvcTestResult changedList = getIfChanged(list, listTag);
        assertThat(changedList).hasStatusOk();
        assertThat(body(changedList).path("content").path(0).path("priceFrom").asString())
                .isEqualTo("120.00");
    }

    @Test
    void soldOutProductIsSeenByTheNextRequest() {
        String tag = etag(get(page()));
        jdbc.sql("UPDATE shop.product_variants SET stock_quantity = 0 WHERE product_id = :id")
                .param("id", product.id())
                .update();

        assertThat(body(getIfChanged(page(), tag)).path("stockStatus").asString())
                .isEqualTo("OUT_OF_STOCK");
    }

    /** Also for someone who still has an answer from when the product was on sale. */
    @Test
    void errorsAreNotKept() {
        String tag = etag(get(page()));
        jdbc.sql("UPDATE shop.products SET is_active = false WHERE id = :id")
                .param("id", product.id())
                .update();

        assertNotKept(getIfChanged(page(), tag), 404);
        assertNotKept(get(PRODUCTS + "?size=0"), 400);
        assertNotKept(get(PRODUCTS + "/filters?category=yok-boyle-bir-kategori"), 404);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/shipping",
                "/cart",
                "/orders",
                "/me",
                "/me/addresses",
                "/me/favorites",
                "/me/favorites/ids",
                "/admin/categories",
                "/admin/products",
                "/admin/orders",
                "/admin/users",
                "/admin/audit-logs",
                "/admin/dashboard",
                "/admin/settings/shipping"
            })
    void everythingElseIsNotKept(String path) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1" + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(adminId, Permissions.ALL.toArray(String[]::new)))
                .exchange();

        assertNotKept(result, 200);
    }

    private String page() {
        return PRODUCTS + "/" + product.slug();
    }

    private void assertNotModified(String uri) {
        MvcTestResult first = get(uri);
        MvcTestResult again = getIfChanged(uri, etag(first));

        assertThat(again)
                .as(uri)
                .hasStatus(304)
                .hasHeader(HttpHeaders.ETAG, etag(first))
                .hasHeader(HttpHeaders.CACHE_CONTROL, first.getResponse().getHeader(HttpHeaders.CACHE_CONTROL));
        assertThat(again.getResponse().getContentAsByteArray()).isEmpty();
    }

    private static void assertNotKept(MvcTestResult result, int status) {
        assertThat(result).hasStatus(status).doesNotContainHeader(HttpHeaders.ETAG);
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    }

    private MvcTestResult getIfChanged(String uri, String etag) {
        return mvc.get().uri(uri).header(HttpHeaders.IF_NONE_MATCH, etag).exchange();
    }

    private static String etag(MvcTestResult result) {
        String etag = result.getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(etag).isNotBlank();
        return etag;
    }
}
