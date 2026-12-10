package com.kovan.shop.catalog.api.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Texts of a category in one locale. */
public record CategoryTranslationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String description) {}
