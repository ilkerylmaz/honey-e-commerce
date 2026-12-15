package com.kovan.shop.cart.domain;

import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;

/**
 * A line with the current facts of its variant.
 *
 * @param lineTotal 0 if the variant is out of stock
 */
public record PricedLine(VariantSnapshot variant, int quantity, BigDecimal lineTotal) {

    public boolean inStock() {
        return variant.stockQuantity() > 0;
    }
}
