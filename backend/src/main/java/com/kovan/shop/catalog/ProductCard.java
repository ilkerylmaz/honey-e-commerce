package com.kovan.shop.catalog;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A sellable product as the storefront's product card shows it, for lists outside the catalog such as the favorites
 * (spec F3 §8). The same facts as a product of {@code GET /products}.
 *
 * @param shortDescription may be null
 * @param coverImage null without images
 * @param priceFrom price of the cheapest active variant
 * @param compareAtPriceFrom old price of that same variant; may be null
 * @param singleVariantId the active variant if there is exactly one, otherwise null
 * @param stockStatus IN_STOCK or OUT_OF_STOCK
 */
public record ProductCard(
        UUID id,
        String slug,
        String name,
        String shortDescription,
        ProductType productType,
        String categorySlug,
        String categoryName,
        CatalogImage coverImage,
        BigDecimal priceFrom,
        BigDecimal compareAtPriceFrom,
        boolean hasMultipleVariants,
        UUID singleVariantId,
        StockStatus stockStatus,
        boolean featured) {}
