package com.kovan.shop.cart.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** The guest cart to merge after a login (spec F3 §5.2). */
public record CartMergeRequest(
        @Schema(description = "Made by the client together with the guest cart; the same id merges only once") @NotNull
        UUID mergeId,

        @Schema(description = "At most 30, each variant once, in the guest's order") @NotNull
        List<@NotNull @Valid CartItemRequest> items) {}
