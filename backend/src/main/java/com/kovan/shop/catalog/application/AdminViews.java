package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.application.AdminCommands.CategoryTexts;
import com.kovan.shop.catalog.application.AdminCommands.ProductTexts;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.CategoryTranslation;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductTranslation;
import com.kovan.shop.catalog.domain.ProductType;
import com.kovan.shop.catalog.domain.ProductVariant;
import com.kovan.shop.catalog.domain.StockStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** What the admin services return (spec F2 §6): inactive content included, exact stock, versions. */
public final class AdminViews {

    private AdminViews() {}

    /** @param productCount all products, inactive ones included */
    public record AdminCategoryView(
            UUID id,
            int sortOrder,
            boolean active,
            long productCount,
            Map<String, CategoryTexts> translations,
            long version,
            Instant updatedAt) {

        static AdminCategoryView of(Category category, long productCount) {
            Map<String, CategoryTexts> texts = new TreeMap<>();
            for (CategoryTranslation translation : category.getTranslations()) {
                texts.put(
                        translation.getLocale(),
                        new CategoryTexts(translation.getSlug(), translation.getName(), translation.getDescription()));
            }
            return new AdminCategoryView(
                    category.getId(),
                    category.getSortOrder(),
                    category.isActive(),
                    productCount,
                    Map.copyOf(texts),
                    category.getVersion(),
                    category.getUpdatedAt());
        }
    }

    public record AdminVariantView(
            UUID id,
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int stockQuantity,
            int lowStockThreshold,
            StockStatus stockStatus,
            boolean active,
            int sortOrder,
            long version) {

        static AdminVariantView of(ProductVariant variant) {
            return new AdminVariantView(
                    variant.getId(),
                    variant.getSku(),
                    variant.getWeightGrams(),
                    variant.getVolumeMl(),
                    variant.getPackaging(),
                    variant.getPrice(),
                    variant.getCompareAtPrice(),
                    variant.getStockQuantity(),
                    variant.getLowStockThreshold(),
                    StockStatus.ofVariant(variant.getStockQuantity(), variant.getLowStockThreshold()),
                    variant.isActive(),
                    variant.getSortOrder(),
                    variant.getVersion());
        }
    }

    /** @param images cover first */
    public record AdminProductView(
            UUID id,
            UUID categoryId,
            ProductType productType,
            int taxRate,
            String originRegion,
            Integer harvestYear,
            boolean active,
            boolean featured,
            Map<String, ProductTexts> translations,
            List<AdminVariantView> variants,
            List<ImageView> images,
            long version,
            Instant createdAt,
            Instant updatedAt) {

        static Map<String, ProductTexts> texts(List<ProductTranslation> translations) {
            Map<String, ProductTexts> texts = new TreeMap<>();
            for (ProductTranslation translation : translations) {
                texts.put(
                        translation.getLocale(),
                        new ProductTexts(
                                translation.getSlug(),
                                translation.getName(),
                                translation.getShortDescription(),
                                translation.getDescription(),
                                translation.getUsageWarnings(),
                                translation.getStorageInfo()));
            }
            return Map.copyOf(texts);
        }
    }

    /**
     * A row of the admin list.
     *
     * @param totalStock stock of the active variants
     * @param outOfStockVariantCount active variants with no stock
     * @param cover null without images
     */
    public record AdminProductSummaryView(
            UUID id,
            String name,
            String slug,
            ProductType productType,
            UUID categoryId,
            String categoryName,
            boolean active,
            boolean featured,
            int variantCount,
            long totalStock,
            int outOfStockVariantCount,
            ImageView cover,
            Instant updatedAt,
            long version) {}
}
