package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * What {@link CatalogReadService} returns (spec F2 §5): only sellable content, texts in tr, stock as a status. No stock
 * quantity, tax rate or low stock threshold.
 */
public final class StorefrontViews {

    private StorefrontViews() {}

    public record CategoryView(UUID id, String slug, String name, String description, long productCount) {}

    /**
     * @param cover null without images
     * @param singleVariantId the active variant if there is exactly one, otherwise null
     * @param stockStatus IN_STOCK or OUT_OF_STOCK
     */
    public record ProductSummaryView(
            UUID id,
            String slug,
            String name,
            String shortDescription,
            ProductType productType,
            String categorySlug,
            String categoryName,
            ImageView cover,
            BigDecimal priceFrom,
            BigDecimal compareAtPriceFrom,
            boolean hasMultipleVariants,
            UUID singleVariantId,
            StockStatus stockStatus,
            boolean featured) {}

    public record VariantView(
            UUID id,
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            StockStatus stockStatus) {}

    public record ProductDetailView(
            ProductSummaryView summary,
            String description,
            String originRegion,
            Integer harvestYear,
            String storageInfo,
            String usageWarnings,
            List<ImageView> images,
            List<VariantView> variants) {}

    public record ProductFiltersView(
            List<ProductType> types,
            List<Integer> weights,
            List<Packaging> packagings,
            List<String> origins,
            List<Integer> harvestYears) {}
}
