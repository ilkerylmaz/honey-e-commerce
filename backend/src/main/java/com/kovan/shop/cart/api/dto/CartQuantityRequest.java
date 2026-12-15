package com.kovan.shop.cart.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The new quantity of a line. The upper limit is a setting, so CartInput checks it. */
public record CartQuantityRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "1 to the limit per line (10)")
        @NotNull
        @Min(1)
        Integer quantity) {}
