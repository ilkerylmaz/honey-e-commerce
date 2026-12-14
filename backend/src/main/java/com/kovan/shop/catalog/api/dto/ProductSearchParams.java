package com.kovan.shop.catalog.api.dto;

import com.kovan.shop.catalog.api.validation.CatalogConstraints;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductSort;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Query of GET /products (spec §3, §5, §5.1). Several values of one filter are OR'ed ({@code type=HONEY&type=POLLEN}),
 * different filters are AND'ed. {@code weight} and {@code packaging} must hold for the same variant. {@code q} is
 * trimmed before validation. Every multi-value filter takes at most {@value #MAX_VALUES} values, so a public request
 * cannot build an arbitrarily large query.
 */
public record ProductSearchParams(
        @Parameter(description = "Category slug; unknown or inactive: 404") @Size(max = CatalogConstraints.SLUG_MAX)
        String category,

        @Parameter(description = "Product types (OR)") @Size(max = MAX_VALUES)
        List<ProductType> type,

        @Parameter(description = "Variant weights in grams (OR)") @Size(max = MAX_VALUES)
        List<Integer> weight,

        @Parameter(description = "Variant packagings (OR)") @Size(max = MAX_VALUES)
        List<Packaging> packaging,

        @Parameter(description = "Origin regions (OR)") @Size(max = MAX_VALUES)
        List<@Size(max = MAX_TEXT) String> origin,

        @Parameter(description = "Harvest years (OR)") @Size(max = MAX_VALUES)
        List<Integer> harvestYear,

        @Parameter(description = "Only featured products") Boolean featured,

        @Parameter(description = "Search text, 2-100 characters after trimming") @Size(min = 2, max = MAX_TEXT)
        String q,

        @Parameter(description = "Default: relevance with q, featured without; relevance needs q")
        ProductSort sort,

        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-48; default 12") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 48;
    public static final int MAX_PAGE = 1000;
    public static final int MAX_VALUES = 10;
    public static final int MAX_TEXT = 100;

    public ProductSearchParams {
        q = q == null ? null : q.strip();
    }
}
