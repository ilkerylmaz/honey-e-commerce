package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.domain.AdminProductStatus;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.ProductType;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Admin write and list requests (spec F2 §6), validated by the caller (§6.2). Translations are keyed by locale; the
 * services require {@code tr}.
 */
public final class AdminCommands {

    private AdminCommands() {}

    public record CategoryTexts(String slug, String name, String description) {}

    public record ProductTexts(
            String slug,
            String name,
            String shortDescription,
            String description,
            String usageWarnings,
            String storageInfo) {}

    public record CategoryCommand(int sortOrder, boolean active, Map<String, CategoryTexts> translations) {

        public CategoryCommand {
            translations = Map.copyOf(Objects.requireNonNull(translations, "translations"));
        }
    }

    public record ProductCommand(
            UUID categoryId,
            ProductType productType,
            int taxRate,
            String originRegion,
            Integer harvestYear,
            boolean featured,
            Map<String, ProductTexts> translations) {

        public ProductCommand {
            Objects.requireNonNull(categoryId, "categoryId");
            Objects.requireNonNull(productType, "productType");
            translations = Map.copyOf(Objects.requireNonNull(translations, "translations"));
        }
    }

    /** A new variant; it starts active. */
    public record VariantCommand(
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int stockQuantity,
            int lowStockThreshold,
            int sortOrder) {}

    /** Everything of a variant except its stock, which has its own endpoint. */
    public record VariantChange(
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int lowStockThreshold,
            int sortOrder,
            boolean active) {}

    /**
     * @param q part of the name or SKU, or null
     * @param categoryId null for all
     */
    public record AdminProductQuery(String q, UUID categoryId, AdminProductStatus status, int page, int size) {

        public AdminProductQuery {
            status = status == null ? AdminProductStatus.all : status;
        }
    }
}
