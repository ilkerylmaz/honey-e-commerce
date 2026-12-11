package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Search (spec F2 §5.1 "Arama", acceptance criteria 8–11): Turkish full text, accent and case insensitivity, typo
 * tolerance by trigram word similarity of the name, relevance order, filters together with search, the per-IP limit.
 * Each test searches inside its own category, because the shared database holds other "Kestane Balı"s.
 *
 * <p>The typo samples pin {@code pg_trgm.word_similarity_threshold} = 0.3: the weakest real typo here is "ceçek" for
 * "Çiçek" (word similarity 0.333), so a threshold of 0.35 would already lose it.
 */
class StorefrontSearchTest extends CatalogApiTest {

    private CategoryRow category;

    @BeforeEach
    void catalog() {
        category = fixtures.category();
        product("Kestane Balı", null, "Karadeniz ormanlarından koyu bal.");
        product("Çiçek Balı", "Yayla çiçeklerinden", null);
        product("Propolis Damla", null, null);
        product("Karakovan Balı", null, null);
        product("Arı Sütü", null, null);
        product("Polen", null, null);
        product("Kekik Balı", null, "Kestane ağaçlarının yakınındaki kovanlardan.");
        fixtures.product(category.id())
                .name("Kestane Balı")
                .active(false)
                .variant(250, null, "10.00")
                .create();
    }

    private void product(String name, String shortDescription, String description) {
        fixtures.product(category.id())
                .name(name)
                .texts(shortDescription, description)
                .variant(250, null, "10.00")
                .create();
    }

    private List<String> names(String query) {
        return names(query, "");
    }

    private List<String> names(String query, String more) {
        MvcTestResult result = mvc.get()
                .uri(PRODUCTS + "?category=" + category.slug() + more)
                .param("q", query)
                .exchange();
        assertThat(result).hasStatusOk();
        return body(result)
                .path("content")
                .valueStream()
                .map(item -> item.path("name").asString())
                .toList();
    }

    /** Criterion 8 and the threshold samples (spec §11: at least 5 typos). */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "kestne, Kestane Balı",
        "kesatne, Kestane Balı",
        "kesyane, Kestane Balı",
        "ceçek, Çiçek Balı",
        "cicke, Çiçek Balı",
        "proplis, Propolis Damla",
        "karakvan, Karakovan Balı",
        "polne, Polen",
        "sutt, Arı Sütü"
    })
    void typosFindTheProduct(String query, String name) {
        assertThat(names(query)).contains(name);
    }

    /** Criterion 9. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"cicek, Çiçek Balı", "ÇİÇEK, Çiçek Balı", "ari sutu, Arı Sütü", "KESTANE BALI, Kestane Balı"})
    void accentsAndCaseDoNotMatter(String query, String name) {
        assertThat(names(query)).contains(name);
    }

    @Test
    void fullTextCoversTheDescriptionsAndRanksTheNameFirst() {
        // Default order with q is relevance: the name (weight A) before the description (weight C).
        assertThat(names("kestane")).containsExactly("Kestane Balı", "Kekik Balı");
        assertThat(names("yayla")).containsExactly("Çiçek Balı");
        assertThat(names("kestane", "&sort=relevance")).containsExactly("Kestane Balı", "Kekik Balı");
    }

    @Test
    void typoMatchesComeAfterFullTextMatches() {
        // "polen" is a full-text hit on "Polen"; the trigram also reaches nothing else here.
        assertThat(names("polen").getFirst()).isEqualTo("Polen");
        // The inactive "Kestane Balı" is never found.
        assertThat(names("kestne")).containsOnlyOnce("Kestane Balı");
    }

    /** Criterion 10. */
    @Test
    void unrelatedTextIsAnEmptyPage() {
        assertThat(names("xqzv")).isEmpty();
        assertThat(names("zeytin")).isEmpty();
        MvcTestResult everywhere = get(PRODUCTS + "?q=xqzv");
        assertThat(everywhere).hasStatusOk();
        assertThat(body(everywhere).path("content")).isEmpty();
        assertThat(body(everywhere).path("page").path("totalElements").asLong()).isZero();
    }

    /** Criterion 11. */
    @Test
    void shortQueryAndRelevanceWithoutQueryAreInvalid() {
        assertFieldErrors(get(PRODUCTS + "?q=a"), tuple("q", "Size"));
        assertFieldErrors(mvc.get().uri(PRODUCTS).param("q", " a ").exchange(), tuple("q", "Size"));
        assertFieldErrors(
                get(PRODUCTS + "?sort=relevance&category=" + category.slug()), tuple("sort", "SORT_REQUIRES_QUERY"));
    }

    @Test
    void searchWorksTogetherWithFiltersAndOtherSorts() {
        assertThat(names("kestne", "&type=POLLEN")).isEmpty();
        assertThat(names("bal", "&type=HONEY&weight=250")).contains("Kestane Balı", "Çiçek Balı");
        assertThat(names("bal", "&weight=999")).isEmpty();
        assertThat(names("bal", "&sort=newest")).contains("Kestane Balı");
    }

    @Test
    void searchIsLimitedPerAddress() {
        // 60 at once; the bucket then refills one request per second, so a few more may pass while the loop runs.
        int passed = 0;
        MvcTestResult limited = null;
        for (int i = 0; i < 120 && limited == null; i++) {
            MvcTestResult result = get(PRODUCTS + "?q=bal&category=" + category.slug());
            if (result.getResponse().getStatus() == 200) {
                passed++;
            } else {
                limited = result;
            }
        }

        assertThat(passed).isBetween(60, 80);
        assertThat(limited).isNotNull();
        assertProblem(limited, 429, "RATE_LIMITED");
        assertThat(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        // Browsing without q is not limited.
        assertThat(get(PRODUCTS + "?category=" + category.slug())).hasStatusOk();
    }
}
