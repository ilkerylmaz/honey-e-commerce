package com.kovan.shop.catalog.api.dto;

import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * An active variant in the storefront (spec §5 "VariantView"). The label ("250 g · Cam") is built by the frontend. No
 * stock quantity, tax rate or low stock threshold: those stay in the admin API.
 */
public record VariantResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String sku,

        @Schema(description = "At least one of weightGrams and volumeMl is set")
        Integer weightGrams,

        Integer volumeMl,
        Packaging packaging,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "VAT included")
        BigDecimal price,

        @Schema(description = "Old price, only when greater than price")
        BigDecimal compareAtPrice,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StockStatus stockStatus) {}
