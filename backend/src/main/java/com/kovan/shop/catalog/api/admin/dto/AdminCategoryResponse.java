package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** A category in the admin API, inactive ones included (spec §6). */
public record AdminCategoryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sortOrder,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isActive")
        boolean isActive,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "All products, inactive ones included; a category with products cannot be deleted")
        long productCount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "By locale; today only tr")
        Map<String, CategoryTranslationResponse> translations,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant updatedAt) {}
