package com.kovan.shop.cart.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The category of a favorite product. */
public record FavoriteCategoryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {}
