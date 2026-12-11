package com.kovan.shop.catalog.domain;

/**
 * Stock as the storefront sees it (spec §3, §5.1); the exact quantity never leaves the admin API. A variant has all
 * three; a product is IN_STOCK if any active variant is in stock, OUT_OF_STOCK otherwise. {@link #ofVariant} and
 * {@link #ofProduct} are the only places where the rule is written down.
 */
public enum StockStatus {
    /** More than the variant's low stock threshold. */
    IN_STOCK,
    /** More than 0 and at most the low stock threshold. */
    LOW_STOCK,
    OUT_OF_STOCK;

    /** 0 is OUT_OF_STOCK, 1..threshold LOW_STOCK, more IN_STOCK. */
    public static StockStatus ofVariant(int stockQuantity, int lowStockThreshold) {
        if (stockQuantity <= 0) {
            return OUT_OF_STOCK;
        }
        return stockQuantity <= lowStockThreshold ? LOW_STOCK : IN_STOCK;
    }

    /** A product never reports LOW_STOCK: it is IN_STOCK as soon as one active variant has stock. */
    public static StockStatus ofProduct(boolean anyActiveVariantInStock) {
        return anyActiveVariantInStock ? IN_STOCK : OUT_OF_STOCK;
    }
}
