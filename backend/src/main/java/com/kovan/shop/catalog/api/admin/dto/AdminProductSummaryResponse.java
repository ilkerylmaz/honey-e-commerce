package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.api.dto.CoverImageResponse;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** A row of the admin product list (spec §6, §9 "Admin ürün listesi"), texts in tr. */
public record AdminProductSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ProductType productType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID categoryId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String categoryName,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isActive")
        boolean isActive,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isFeatured")
        boolean isFeatured,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "All variants, inactive ones included")
        int variantCount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Stock of the active variants")
        long totalStock,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Active variants with no stock")
        int outOfStockVariantCount,

        CoverImageResponse coverImage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant updatedAt,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Optimistic locking version, for the row's active switch (PATCH /products/{id}/active)")
        long version) {}
