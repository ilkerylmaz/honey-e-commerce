package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductSort;
import com.kovan.shop.catalog.domain.ProductType;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * What a storefront list query selects (spec §5, §5.1), already resolved by the service: the category is an id, the
 * sort is decided, {@code q} is trimmed or null. Empty lists mean "no filter".
 *
 * @param categoryId an active category, or null for all
 * @param sort {@link ProductSort#relevance} only together with {@code q}
 */
public record StorefrontCriteria(
        UUID categoryId,
        List<ProductType> types,
        List<Integer> weights,
        List<Packaging> packagings,
        List<String> origins,
        List<Integer> harvestYears,
        boolean featuredOnly,
        String q,
        ProductSort sort,
        int page,
        int size) {

    public StorefrontCriteria {
        types = types == null ? List.of() : List.copyOf(types);
        weights = weights == null ? List.of() : List.copyOf(weights);
        packagings = packagings == null ? List.of() : List.copyOf(packagings);
        origins = origins == null ? List.of() : List.copyOf(origins);
        harvestYears = harvestYears == null ? List.of() : List.copyOf(harvestYears);
        Objects.requireNonNull(sort, "sort");
        if (sort == ProductSort.relevance && q == null) {
            throw new IllegalArgumentException("relevance needs q");
        }
    }

    long offset() {
        return (long) page * size;
    }
}
