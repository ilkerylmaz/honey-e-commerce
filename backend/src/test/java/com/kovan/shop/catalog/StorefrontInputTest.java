package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Hostile or malformed public query parameters (spec F2 §5.1; security review of 2.3): control characters and empty
 * filter elements are a 400 with the parameter as the field, never a 500; a slug that cannot exist is a plain 404.
 */
class StorefrontInputTest extends CatalogApiTest {

    /** NUL used to reach Postgres and fail there (500). */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "/api/v1/products?q=bal%00, q",
        "/api/v1/products?q=%E2%80%AEbal, q",
        "/api/v1/products?q=bal%07bal, q",
        "/api/v1/products?category=%00, category",
        "/api/v1/products?category=bal%00, category",
        "/api/v1/products?category=Bal%20Kategorisi, category",
        "/api/v1/products?origin=Rize&origin=%00, origin",
        "/api/v1/products?origin=Ri%E2%80%8Bze, origin",
        "/api/v1/products/filters?category=%00, category",
        "/api/v1/products/filters?category=bal%00, category"
    })
    void controlCharactersAndMalformedSlugsAreValidationErrors(String uri, String field) {
        assertFieldErrors(getEncoded(uri), tuple(field, "Pattern"));
    }

    /** An empty element binds as null; it used to end in a NullPointerException (500). */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "/api/v1/products?type=HONEY%2C, type",
        "/api/v1/products?type=HONEY&type=, type",
        "/api/v1/products?weight=250&weight=, weight",
        "/api/v1/products?weight=1%2C%2C2, weight",
        "/api/v1/products?packaging=GLASS%2C, packaging",
        "/api/v1/products?harvestYear=2024&harvestYear=, harvestYear",
        "/api/v1/products/filters?type=HONEY%2C, type",
        "/api/v1/products/filters?type=POLLEN&type=, type"
    })
    void emptyFilterElementsAreValidationErrors(String uri, String field) {
        assertFieldErrors(getEncoded(uri), tuple(field, "NotNull"));
    }

    @Test
    void validInputStillWorks() {
        CategoryRow category = fixtures.category();
        String product = fixtures.product(category.id())
                .origin("Rize")
                .variant(250, "GLASS", "10.00")
                .create()
                .slug();

        assertThat(slugs(getOk(PRODUCTS + "?origin=Rize&weight=250&packaging=GLASS&category=" + category.slug())))
                .containsExactly(product);
        // An empty category= is no filter (intended); a padded slug is still the slug.
        assertThat(getEncoded(PRODUCTS + "?category=&size=1")).hasStatusOk();
        assertThat(getEncoded(PRODUCTS + "/filters?category=")).hasStatusOk();
        assertThat(slugs(body(getEncoded(PRODUCTS + "?category=%20" + category.slug() + "%20"))))
                .containsExactly(product);
        // Plain Turkish text passes the control character rule.
        assertThat(getEncoded(PRODUCTS + "?q=%C3%A7i%C3%A7ek%20bal%C4%B1")).hasStatusOk();
    }

    /** A slug no product can have: 404 like an unknown one (the statement count is checked in CatalogQueryCountTest). */
    @ParameterizedTest
    @ValueSource(strings = {"Bal", "bal--bal", "-bal", "bal_1", "%C3%A7i%C3%A7ek"})
    void malformedProductSlugIsNotFound(String slug) {
        assertProblem(getEncoded(PRODUCTS + "/" + slug), 404, "RESOURCE_NOT_FOUND");
    }

    /** An encoded NUL in the path never reaches the controller: Spring Security's firewall refuses it. */
    @Test
    void nulInTheProductPathIsRefused() {
        assertThat(getEncoded(PRODUCTS + "/bal%00")).hasStatus4xxClientError();
    }

    @Test
    void overlongProductSlugIsNotFound() {
        assertProblem(get(PRODUCTS + "/" + "a".repeat(121)), 404, "RESOURCE_NOT_FOUND");
    }
}
