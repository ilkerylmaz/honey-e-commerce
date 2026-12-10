package com.kovan.shop.catalog.domain;

/**
 * Stock as the storefront sees it (spec §3, §5.1); the exact quantity never leaves the admin API. A variant has all
 * three; a product is IN_STOCK if any active variant is in stock, OUT_OF_STOCK otherwise.
 */
public enum StockStatus {
    /** More than the variant's low stock threshold. */
    IN_STOCK,
    /** More than 0 and at most the low stock threshold. */
    LOW_STOCK,
    OUT_OF_STOCK
}
