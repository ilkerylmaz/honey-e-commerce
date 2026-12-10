package com.kovan.shop.catalog.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** An active category of the storefront (spec §5), texts in tr. */
public record CategoryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String description,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Sellable products in the category (spec §5.1)")
        long productCount) {}
