package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * Acceptance criterion 26 (spec F2 §5.1 "Sorgu sayısı", §11): a list request runs the same small number of SQL
 * statements whatever the page size, so there is no N+1; the product page is bounded too. Counted at the JDBC level
 * ({@link StatementCounter}), which sees the native queries that Hibernate statistics would miss.
 */
@Import(StatementCounter.Config.class)
class CatalogQueryCountTest extends CatalogApiTest {

    private static final int LIST_LIMIT = 5;

    private CategoryRow category;
    private final List<ProductRow> products = new ArrayList<>();

    @BeforeEach
    void fiftyProducts() {
        category = fixtures.category();
        Instant now = Instant.now();
        for (int i = 0; i < 50; i++) {
            products.add(fixtures.product(category.id())
                    .name("Sayım Balı " + i)
                    .featured(i % 3 == 0)
                    .createdAt(now.minusSeconds(i))
                    .images(2)
                    .variant(250, "GLASS", "100.00")
                    .variant(500, "TIN", "180.00")
                    .create());
        }
    }

    @Test
    void listCostsTheSameForAnyPageSize() {
        int small = statements(PRODUCTS + "?size=12&category=" + category.slug(), 12);
        int large = statements(PRODUCTS + "?size=48&category=" + category.slug(), 48);

        assertThat(large).isEqualTo(small).isBetween(2, LIST_LIMIT);
    }

    @Test
    void searchCostsTheSameForAnyPageSize() {
        int small = statements(PRODUCTS + "?q=sayim&size=12&category=" + category.slug(), 12);
        int large = statements(PRODUCTS + "?q=sayim&size=48&category=" + category.slug(), 48);

        assertThat(large).isEqualTo(small).isBetween(2, LIST_LIMIT);
    }

    @Test
    void filteredListWithoutCategoryIsBoundedToo() {
        int small = statements(PRODUCTS + "?size=12&weight=250&packaging=GLASS&type=HONEY", 12);
        int large = statements(PRODUCTS + "?size=48&weight=250&packaging=GLASS&type=HONEY", 48);

        assertThat(large).isEqualTo(small).isBetween(2, LIST_LIMIT);
    }

    @Test
    void productPageIsBounded() {
        int[] count = new int[1];
        count[0] = StatementCounter.count(() ->
                assertThat(get(PRODUCTS + "/" + products.getFirst().slug())).hasStatusOk());

        assertThat(count[0]).isLessThanOrEqualTo(4);
    }

    /** Review fix 4: a slug that cannot exist is answered without the database. */
    @Test
    void malformedProductSlugCostsNoStatement() {
        for (String slug : List.of("Bal-Bali", "bal--bali", "a".repeat(121))) {
            assertThat(StatementCounter.count(
                            () -> assertProblem(get(PRODUCTS + "/" + slug), 404, "RESOURCE_NOT_FOUND")))
                    .as(slug)
                    .isZero();
        }
        // A well-formed unknown slug is looked up.
        assertThat(StatementCounter.count(
                        () -> assertProblem(get(PRODUCTS + "/yok-boyle-bir-urun"), 404, "RESOURCE_NOT_FOUND")))
                .isPositive();
    }

    @Test
    void categoriesAndFiltersAreOneStatementEach() {
        assertThat(StatementCounter.count(() -> assertThat(get(CATEGORIES)).hasStatusOk()))
                .isEqualTo(1);
        assertThat(StatementCounter.count(() -> assertThat(get(PRODUCTS + "/filters?category=" + category.slug()))
                        .hasStatusOk()))
                .isEqualTo(2);
    }

    @Test
    void adminListCostsTheSameForAnyPageSize() {
        int small = adminStatements("/products?size=20&q=sayim", 20);
        int large = adminStatements("/products?size=100&q=sayim", 50);

        assertThat(large).isEqualTo(small).isBetween(2, LIST_LIMIT);
    }

    /** The admin's categories come from JPA, each with its translations and number of products (spec F6 §5.1). */
    @Test
    void adminCategoriesCostTheSameForAnyNumber() {
        int few = adminStatements("/categories", 1);
        for (int i = 0; i < 10; i++) {
            fixtures.product(fixtures.category().id())
                    .variant(250, "GLASS", "100.00")
                    .create();
        }

        assertThat(adminStatements("/categories", 11)).isEqualTo(few).isEqualTo(2);
    }

    private int statements(String uri, int expectedItems) {
        MvcTestResult[] result = new MvcTestResult[1];
        int count = StatementCounter.count(() -> result[0] = get(uri));
        assertThat(result[0]).hasStatusOk();
        assertThat(body(result[0]).path("content").size()).isEqualTo(expectedItems);
        return count;
    }

    private int adminStatements(String path, int expectedItems) {
        MvcTestResult[] result = new MvcTestResult[1];
        int count = StatementCounter.count(() -> result[0] = adminGet(path));
        assertThat(result[0]).hasStatusOk();
        JsonNode body = body(result[0]);
        assertThat((body.isArray() ? body : body.path("content")).size()).isGreaterThanOrEqualTo(expectedItems);
        return count;
    }
}
