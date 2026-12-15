package com.kovan.shop.catalog.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** A product in the storefront list (spec §5 "ProductSummary"). */
public record ProductSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String shortDescription,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ProductType productType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CategoryRef category,
        CoverImageResponse coverImage,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Price of the cheapest active variant")
        BigDecimal priceFrom,

        @Schema(description = "compareAtPrice of that same variant, if it has one")
        BigDecimal compareAtPriceFrom,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasMultipleVariants,

        @Schema(description = "The active variant if there is exactly one (spec F3 §3, add to cart from the card)")
        UUID singleVariantId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "IN_STOCK or OUT_OF_STOCK")
        StockStatus stockStatus,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isFeatured")
        boolean isFeatured) {}
