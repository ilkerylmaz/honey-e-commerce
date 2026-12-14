package com.kovan.shop.catalog.api.dto;

import static com.kovan.shop.catalog.api.dto.ProductSearchParams.MAX_VALUES;

import com.kovan.shop.catalog.api.validation.CatalogConstraints;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Query of GET /products/filters (spec §5): the selection whose filter values are listed. */
public record ProductFilterParams(
        @Parameter(description = "Category slug; unknown or inactive: 404") @Size(max = CatalogConstraints.SLUG_MAX)
        String category,

        @Parameter(description = "Product types (OR)") @Size(max = MAX_VALUES)
        List<ProductType> type) {}
