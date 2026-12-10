package com.kovan.shop.catalog.api.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.api.admin.dto.CategoryCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.CategoryTranslationRequest;
import com.kovan.shop.catalog.api.admin.dto.ProductCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.ProductTranslationRequest;
import com.kovan.shop.catalog.api.admin.dto.VariantCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.VariantUpdateRequest;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The catalog's own field codes (spec §6.1, §6.2). The message template is the code that ApiExceptionHandler reports as
 * errors[].code; CatalogAccessTest checks that end to end.
 */
class CatalogRequestValidationTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    private static final CategoryTranslationRequest CATEGORY_TR = new CategoryTranslationRequest("bal", "Bal", null);

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    @Test
    void translationsWithExactlyTrAreValid() {
        assertThat(violations(category(Map.of("tr", CATEGORY_TR)))).isEmpty();
    }

    @Test
    void missingTranslationsAreNotNull() {
        assertThat(violations(category(null)))
                .containsExactly(tuple("translations", "{jakarta.validation.constraints.NotNull.message}"));
    }

    @Test
    void otherLocaleIsUnsupported() {
        assertThat(violations(category(Map.of("en", CATEGORY_TR))))
                .containsExactly(tuple("translations", "LOCALE_UNSUPPORTED"));
    }

    @Test
    void additionalLocaleIsUnsupported() {
        Map<String, CategoryTranslationRequest> translations = new LinkedHashMap<>();
        translations.put("tr", CATEGORY_TR);
        translations.put("en", CATEGORY_TR);

        assertThat(violations(category(translations))).containsExactly(tuple("translations", "LOCALE_UNSUPPORTED"));
    }

    @Test
    void emptyTranslationsAreUnsupported() {
        assertThat(violations(category(Map.of()))).containsExactly(tuple("translations", "LOCALE_UNSUPPORTED"));
    }

    @Test
    void localeKeysAreCaseSensitive() {
        assertThat(violations(category(Map.of("TR", CATEGORY_TR))))
                .containsExactly(tuple("translations", "LOCALE_UNSUPPORTED"));
    }

    @Test
    void translationContentsAreValidatedToo() {
        assertThat(violations(category(Map.of("tr", new CategoryTranslationRequest("Bal Kategorisi", "Bal", null)))))
                .containsExactly(tuple("translations[tr].slug", "{jakarta.validation.constraints.Pattern.message}"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 10, 20})
    void allowedTaxRatesAreValid(int rate) {
        assertThat(violations(product(rate))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 2, 8, 18, 100})
    void otherTaxRatesAreInvalid(int rate) {
        assertThat(violations(product(rate))).containsExactly(tuple("taxRate", "TAX_RATE_INVALID"));
    }

    @Test
    void compareAtPriceMayBeEmptyOrGreater() {
        assertThat(violations(variant("100.00", null, 250, null))).isEmpty();
        assertThat(violations(variant("100.00", "100.01", 250, null))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100.00", "100", "99.99"})
    void compareAtPriceNotGreaterIsInvalid(String compareAtPrice) {
        assertThat(violations(variant("100.00", compareAtPrice, 250, null)))
                .containsExactly(tuple("compareAtPrice", "COMPARE_AT_PRICE_NOT_GREATER"));
    }

    @Test
    void compareAtPriceIsNotComparedWithoutPrice() {
        assertThat(violations(variant(null, "10.00", 250, null)))
                .containsExactly(tuple("price", "{jakarta.validation.constraints.NotNull.message}"));
    }

    @Test
    void weightOrVolumeIsEnough() {
        assertThat(violations(variant("10.00", null, 250, null))).isEmpty();
        assertThat(violations(variant("10.00", null, null, 30))).isEmpty();
        assertThat(violations(variant("10.00", null, 250, 30))).isEmpty();
    }

    @Test
    void variantWithoutSizeIsInvalid() {
        assertThat(violations(variant("10.00", null, null, null)))
                .containsExactly(tuple("weightGrams", "VARIANT_SIZE_REQUIRED"));
    }

    @Test
    void variantUpdateHasTheSameCrossFieldRules() {
        VariantUpdateRequest update = new VariantUpdateRequest(
                "KB-250", null, null, null, new BigDecimal("10.00"), new BigDecimal("9.00"), 5, 0, true, 0L);

        assertThat(violations(update))
                .containsExactlyInAnyOrder(
                        tuple("weightGrams", "VARIANT_SIZE_REQUIRED"),
                        tuple("compareAtPrice", "COMPARE_AT_PRICE_NOT_GREATER"));
    }

    @Test
    void variantsInsideAProductAreValidated() {
        ProductCreateRequest request = new ProductCreateRequest(
                UUID.randomUUID(),
                ProductType.HONEY,
                1,
                null,
                null,
                null,
                Map.of("tr", productTr()),
                List.of(variant("10.00", null, null, null)));

        assertThat(violations(request)).containsExactly(tuple("variants[0].weightGrams", "VARIANT_SIZE_REQUIRED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"kb-250", "-KB", "KB 250", "KB_250", "KÇ-1"})
    void skuMustMatchTheFormat(String sku) {
        VariantCreateRequest request = new VariantCreateRequest(
                sku, 250, null, Packaging.GLASS, new BigDecimal("10.00"), null, null, null, null);

        assertThat(violations(request))
                .containsExactly(tuple("sku", "{jakarta.validation.constraints.Pattern.message}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "10.001", "10000000.00"})
    void priceMustBePositiveWithTwoDecimalsAndBounded(String price) {
        assertThat(violations(variant(price, null, 250, null)))
                .extracting(t -> t.toArray()[0])
                .containsOnly("price");
    }

    @Test
    void uploadAltTextIsTrimmedAndBlankIsNone() {
        var file = new org.springframework.mock.web.MockMultipartFile("file", new byte[] {1});

        assertThat(new com.kovan.shop.catalog.api.admin.dto.ImageUpload(file, "  Kavanoz  ").altText())
                .isEqualTo("Kavanoz");
        assertThat(new com.kovan.shop.catalog.api.admin.dto.ImageUpload(file, "   ").altText())
                .isNull();
        assertThat(new com.kovan.shop.catalog.api.admin.dto.ImageUpload(file, null).altText())
                .isNull();
    }

    @Test
    void nullTranslationValueIsNotNull() {
        java.util.Map<String, CategoryTranslationRequest> translations = new java.util.HashMap<>();
        translations.put("tr", null);

        assertThat(violations(category(translations)))
                .containsExactly(
                        tuple("translations[tr].<map value>", "{jakarta.validation.constraints.NotNull.message}"));
    }

    private static CategoryCreateRequest category(Map<String, CategoryTranslationRequest> translations) {
        return new CategoryCreateRequest(0, true, translations);
    }

    private static ProductTranslationRequest productTr() {
        return new ProductTranslationRequest("kestane-bali", "Kestane Balı", null, null, null, null);
    }

    private static ProductCreateRequest product(int taxRate) {
        return new ProductCreateRequest(
                UUID.randomUUID(),
                ProductType.HONEY,
                taxRate,
                "Zonguldak",
                2026,
                false,
                Map.of("tr", productTr()),
                null);
    }

    private static VariantCreateRequest variant(String price, String compareAtPrice, Integer grams, Integer ml) {
        return new VariantCreateRequest(
                "KB-250",
                grams,
                ml,
                Packaging.GLASS,
                price == null ? null : new BigDecimal(price),
                compareAtPrice == null ? null : new BigDecimal(compareAtPrice),
                null,
                null,
                null);
    }

    private static List<org.assertj.core.groups.Tuple> violations(Object request) {
        Set<ConstraintViolation<Object>> violations = VALIDATOR.validate(request);
        return violations.stream()
                .map(v -> tuple(v.getPropertyPath().toString(), v.getMessageTemplate()))
                .toList();
    }
}
