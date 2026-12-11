package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductSort;
import com.kovan.shop.catalog.domain.ProductType;
import java.util.List;

/**
 * A storefront list request (spec F2 §5, §5.1), validated by the caller. Null lists mean no filter.
 *
 * @param categorySlug null for all categories
 * @param featuredOnly only featured products
 * @param q trimmed search text, or null
 * @param sort null for the default: relevance with {@code q}, featured without
 * @param page from 0
 * @param size page size
 */
public record ProductQuery(
        String categorySlug,
        List<ProductType> types,
        List<Integer> weights,
        List<Packaging> packagings,
        List<String> origins,
        List<Integer> harvestYears,
        boolean featuredOnly,
        String q,
        ProductSort sort,
        int page,
        int size) {}
