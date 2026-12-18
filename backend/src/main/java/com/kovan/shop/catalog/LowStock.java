package com.kovan.shop.catalog;

import java.util.List;
import java.util.UUID;

/**
 * The variants on sale whose stock is at their low stock threshold or below, sold out ones included.
 *
 * @param total all of them, also those that are not in {@code variants}
 * @param variants the least stock first
 */
public record LowStock(int total, List<Variant> variants) {

    public record Variant(
            UUID variantId,
            UUID productId,
            String sku,
            String productName,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            int stockQuantity,
            int lowStockThreshold) {}
}
