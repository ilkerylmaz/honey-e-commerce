package com.kovan.shop.catalog.api.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Texts of a product in one locale. */
public record ProductTranslationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String shortDescription,
        String description,
        String usageWarnings,
        String storageInfo) {}
