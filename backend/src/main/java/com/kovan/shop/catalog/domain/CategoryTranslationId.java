package com.kovan.shop.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link CategoryTranslation}: (category_id, locale). categoryId is filled from the category. */
@Embeddable
public class CategoryTranslationId implements Serializable {

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(nullable = false, length = 2)
    private String locale;

    protected CategoryTranslationId() {}

    CategoryTranslationId(String locale) {
        this.locale = Objects.requireNonNull(locale);
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public String getLocale() {
        return locale;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CategoryTranslationId that
                && Objects.equals(categoryId, that.categoryId)
                && Objects.equals(locale, that.locale);
    }

    @Override
    public int hashCode() {
        return Objects.hash(categoryId, locale);
    }
}
