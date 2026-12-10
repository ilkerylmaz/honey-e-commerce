package com.kovan.shop.catalog.api.admin.dto;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.STOCK_MAX;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** PUT /admin/variants/{id}/stock (spec §3, §6): sets the stock to an absolute value. */
public record StockUpdateRequest(
        @Schema(description = "New stock, 0-1 000 000") @NotNull @Min(0) @Max(STOCK_MAX)
        Integer quantity,

        @Schema(description = "Version of the variant that was read; a mismatch is 409 CONCURRENT_MODIFICATION")
        @NotNull
        Long version) {}
