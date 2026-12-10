package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The full admin view of a product (spec §6): texts, all variants with stock, images in order, version. */
public record AdminProductResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID categoryId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ProductType productType,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "VAT percent")
        int taxRate,

        String originRegion,
        Integer harvestYear,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isActive")
        boolean isActive,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isFeatured")
        boolean isFeatured,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "By locale; today only tr")
        Map<String, ProductTranslationResponse> translations,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<AdminVariantResponse> variants,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<AdminImageResponse> images,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant updatedAt) {}
