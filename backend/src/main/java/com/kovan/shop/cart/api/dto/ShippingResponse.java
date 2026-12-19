package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.domain.ShippingRule;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** What shipping costs. */
public record ShippingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "VAT included")
        BigDecimal flatFee,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Shipping is free from this subtotal on; with 0.00 always")
        BigDecimal freeThreshold) {

    public static ShippingResponse of(ShippingRule rule) {
        return new ShippingResponse(rule.flatFee(), rule.freeThreshold());
    }
}
