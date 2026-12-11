package com.kovan.shop.catalog.api;

import com.kovan.shop.catalog.api.validation.CatalogConstraints;
import com.kovan.shop.catalog.api.validation.PlainText;
import com.kovan.shop.common.domain.FieldValidationException;
import java.util.List;

/**
 * Checks of the public catalog query parameters that Bean Validation on the parameter records does not make (spec F2
 * §5.1). They are made here rather than with new annotations so that the published contract stays as it is; failures
 * look the same, 400 VALIDATION_FAILED with the parameter as {@code field}.
 */
final class StorefrontParams {

    static final String NOT_NULL = "NotNull";

    private StorefrontParams() {}

    /**
     * A category slug, if given. An empty {@code category=} means no category filter, on purpose: a cleared filter in the
     * frontend may still send the parameter.
     */
    static void checkCategory(String category) {
        if (category != null && !category.isBlank() && !CatalogConstraints.isSlug(category.strip())) {
            throw new FieldValidationException("category", PlainText.CODE);
        }
    }

    /**
     * An empty element of a multi-value filter ({@code type=HONEY,}, {@code weight=1,,2}, {@code weight=250&weight=})
     * binds as null; it names nothing, so it is rejected rather than ignored.
     */
    static void checkValues(String field, List<?> values) {
        if (values != null && values.contains(null)) {
            throw new FieldValidationException(field, NOT_NULL);
        }
    }

    /** Free text of one line: no control or format characters (NUL would otherwise fail in the database). */
    static void checkLine(String field, String value) {
        PlainText.requireLine(field, value);
    }

    static void checkLines(String field, List<String> values) {
        checkValues(field, values);
        if (values != null) {
            values.forEach(value -> PlainText.requireLine(field, value));
        }
    }
}
