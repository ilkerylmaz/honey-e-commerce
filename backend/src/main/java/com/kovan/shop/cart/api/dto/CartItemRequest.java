package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.domain.CartLine;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** A variant and how many of it. The upper limit of the quantity is a setting, so CartInput checks it. */
public record CartItemRequest(
        @NotNull UUID variantId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "1 to the limit per line (10)")
        @NotNull
        @Min(1)
        Integer quantity) {

    public CartLine toLine() {
        return new CartLine(variantId, quantity);
    }
}
