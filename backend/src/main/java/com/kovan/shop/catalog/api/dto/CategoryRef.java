package com.kovan.shop.catalog.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The category of a product, for links and the breadcrumb. */
public record CategoryRef(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {}
