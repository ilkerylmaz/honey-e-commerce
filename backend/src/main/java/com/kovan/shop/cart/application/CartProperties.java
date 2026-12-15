package com.kovan.shop.cart.application;

import com.kovan.shop.cart.domain.CartLimits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Checked at startup.
 *
 * @param maxQuantityPerLine at most 99, the database's own limit (cart_items_quantity_ck)
 * @param maxLines different variants in one cart
 */
@ConfigurationProperties("app.cart")
@Validated
public record CartProperties(
        @Min(1) @Max(99) int maxQuantityPerLine,
        @Min(1) @Max(100) int maxLines) {

    CartLimits limits() {
        return new CartLimits(maxQuantityPerLine, maxLines);
    }
}
