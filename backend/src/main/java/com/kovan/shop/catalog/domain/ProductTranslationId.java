package com.kovan.shop.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link ProductTranslation}: (product_id, locale). productId is filled from the product. */
@Embeddable
public class ProductTranslationId implements Serializable {

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(nullable = false, length = 2)
    private String locale;

    protected ProductTranslationId() {}

    ProductTranslationId(String locale) {
        this.locale = Objects.requireNonNull(locale);
    }

    public UUID getProductId() {
        return productId;
    }

    public String getLocale() {
        return locale;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ProductTranslationId that
                && Objects.equals(productId, that.productId)
                && Objects.equals(locale, that.locale);
    }

    @Override
    public int hashCode() {
        return Objects.hash(productId, locale);
    }
}
