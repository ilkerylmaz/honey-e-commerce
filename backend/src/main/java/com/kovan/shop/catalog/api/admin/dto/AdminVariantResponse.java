package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** A variant in the admin API, with its exact stock (spec §6). */
public record AdminVariantResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String sku,
        Integer weightGrams,
        Integer volumeMl,
        Packaging packaging,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal price,
        BigDecimal compareAtPrice,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int stockQuantity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int lowStockThreshold,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StockStatus stockStatus,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isActive")
        boolean isActive,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sortOrder,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
