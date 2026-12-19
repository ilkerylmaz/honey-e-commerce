package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.domain.ShippingRule;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Both amounts from 0.00 to 99999.99 (spec F5 §5.7). */
public record ShippingSettingsRequest(
        @Schema(description = "VAT included") @NotNull @DecimalMin("0") @Digits(integer = 5, fraction = 2)
        BigDecimal flatFee,

        @Schema(description = "Shipping is free from this subtotal on; with 0.00 always")
        @NotNull
        @DecimalMin("0")
        @Digits(integer = 5, fraction = 2)
        BigDecimal freeThreshold) {

    public ShippingRule toRule() {
        return new ShippingRule(flatFee, freeThreshold);
    }
}
