package com.kovan.shop.cart.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** A guest cart. How many lines it may have is a setting, so CartInput checks it. */
public record CartPreviewRequest(
        @Schema(description = "At most 30, each variant once; may be empty") @NotNull
        List<@NotNull @Valid CartItemRequest> items) {}
