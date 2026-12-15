package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.application.CartView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** What the cart costs. Lines out of stock do not count. */
public record CartSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Sum of the quantities")
        int itemCount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal subtotal,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "0.00 for an empty cart and from freeShippingThreshold on")
        BigDecimal shippingFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal freeShippingThreshold,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Missing to free shipping, 0.00 if reached")
        BigDecimal freeShippingRemaining) {

    static CartSummaryResponse of(CartView cart) {
        return new CartSummaryResponse(
                cart.contents().itemCount(),
                cart.contents().subtotal(),
                cart.shipping().fee(),
                cart.total(),
                cart.shipping().freeThreshold(),
                cart.shipping().remaining());
    }
}
