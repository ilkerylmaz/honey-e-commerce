package com.kovan.shop.cart.domain;

import java.util.Objects;
import java.util.UUID;

/** What a cart remembers of a line: never a price, a name or an image (spec F3 §3). */
public record CartLine(UUID variantId, int quantity) {

    public CartLine {
        Objects.requireNonNull(variantId, "variantId");
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }
}
