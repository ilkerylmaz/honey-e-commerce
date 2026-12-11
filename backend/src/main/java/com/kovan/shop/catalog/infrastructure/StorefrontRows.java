package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Projections of the storefront queries ({@link StorefrontQueries}). Texts are the tr translation. */
public final class StorefrontRows {

    private StorefrontRows() {}

    /** The first image of a product; {@code storageKey} still has to become a URL. */
    public record ImageRow(UUID id, String storageKey, String altText, int sortOrder) {}

    /**
     * A sellable product as the list shows it.
     *
     * @param priceFrom price of the cheapest active variant
     * @param compareAtPriceFrom compare-at price of that same variant
     * @param activeVariantCount at least 1
     * @param anyActiveVariantInStock whether some active variant has stock
     * @param cover null if the product has no image
     */
    public record ProductRow(
            UUID id,
            String slug,
            String name,
            String shortDescription,
            ProductType productType,
            String categorySlug,
            String categoryName,
            boolean featured,
            BigDecimal priceFrom,
            BigDecimal compareAtPriceFrom,
            long activeVariantCount,
            boolean anyActiveVariantInStock,
            ImageRow cover) {}

    /** A product page: the list fields plus the long texts and product facts. */
    public record ProductDetailRow(
            ProductRow summary,
            String description,
            String originRegion,
            Integer harvestYear,
            String storageInfo,
            String usageWarnings) {}

    /** An active variant; the quantity is only used to derive the stock status. */
    public record VariantRow(
            UUID id,
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int stockQuantity,
            int lowStockThreshold) {}

    /** An active category with the number of its sellable products. */
    public record CategoryRow(UUID id, String slug, String name, String description, long productCount) {}

    /** Distinct values among sellable products, each list sorted. */
    public record FilterValuesRow(
            List<ProductType> types,
            List<Integer> weights,
            List<Packaging> packagings,
            List<String> origins,
            List<Integer> harvestYears) {}

    /** One page of a list and the size of the whole list. */
    public record PageRows<T>(List<T> content, long total) {}
}
