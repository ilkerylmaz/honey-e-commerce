package com.kovan.shop.catalog.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The first image of a product (spec §3 "Görsel"). */
public record CoverImageResponse(
        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Absolute URL or a path from the site root (spec §6.1)")
        String url,

        String altText) {}
