package com.kovan.shop.common.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ConstraintViolationsTest {

    @Test
    void findsTheConstraintInTheCauseChain() {
        var ex = new DataIntegrityViolationException("x", violation("product_variants_sku_uk"));

        assertThat(ConstraintViolations.violates(ex, "product_variants_sku_uk")).isTrue();
        assertThat(ConstraintViolations.violates(ex, "PRODUCT_VARIANTS_SKU_UK")).isTrue();
        assertThat(ConstraintViolations.violates(ex, "product_variants_size_uk"))
                .isFalse();
    }

    @Test
    void ignoresASchemaPrefix() {
        var ex = new DataIntegrityViolationException("x", violation("shop.category_translations_locale_slug_uk"));

        assertThat(ConstraintViolations.violates(ex, "category_translations_locale_slug_uk"))
                .isTrue();
    }

    @Test
    void otherFailuresAreNoViolation() {
        assertThat(ConstraintViolations.violates(new IllegalStateException("boom"), "any_uk"))
                .isFalse();
        assertThat(ConstraintViolations.violates(new DataIntegrityViolationException("x", violation(null)), "any_uk"))
                .isFalse();
    }

    private static ConstraintViolationException violation(String constraint) {
        return new ConstraintViolationException("violation", new SQLException("23505"), constraint);
    }
}
