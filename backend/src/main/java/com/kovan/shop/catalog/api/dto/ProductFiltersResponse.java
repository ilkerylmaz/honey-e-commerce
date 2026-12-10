package com.kovan.shop.catalog.api.dto;

import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Filter values that sellable products of the selection actually have (spec §5), each list sorted. */
public record ProductFiltersResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ProductType> types,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Variant weights in grams")
        List<Integer> weights,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Packaging> packagings,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> origins,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Integer> harvestYears) {}
