package com.kovan.shop.common.api;

import io.swagger.v3.oas.annotations.media.Schema;

/** Position of a {@link PageResponse} in the whole list. {@code number} counts from 0. */
public record PageMeta(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalElements,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {}
