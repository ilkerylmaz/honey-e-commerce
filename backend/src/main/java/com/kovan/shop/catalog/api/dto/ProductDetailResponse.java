package com.kovan.shop.catalog.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.domain.ProductType;
import com.kovan.shop.catalog.domain.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A product page (spec §5 "ProductDetail"): the summary fields, the texts, the images in order and the active variants.
 * Optional texts are null when empty; the page shows only those that are set.
 */
public record ProductDetailResponse(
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

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "IN_STOCK or OUT_OF_STOCK")
        StockStatus stockStatus,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isFeatured")
        boolean isFeatured,

        @Schema(description = "Markdown; render without raw HTML (spec §6.1)")
        String description,

        String originRegion,
        Integer harvestYear,
        String storageInfo,
        String usageWarnings,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ImageResponse> images,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<VariantResponse> variants) {}
