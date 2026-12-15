package com.kovan.shop.catalog;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A variant with its product as it is now, for the cart and for ordering (spec F3 §8). Also given for variants that
 * cannot be bought any more, so that a caller can still name them.
 *
 * @param productName tr text, like the slug
 * @param coverImage null without images
 * @param weightGrams null if the size is a volume
 * @param volumeMl null if the size is a weight
 * @param packaging may be null
 * @param originRegion may be null
 * @param price VAT included
 * @param stockQuantity internal: never part of a public response (spec F2 §5)
 * @param stockStatus what the public may know of the stock
 * @param sellable the variant, its product and its category are active; says nothing about stock
 */
public record VariantSnapshot(
        UUID variantId,
        UUID productId,
        String productSlug,
        String productName,
        CatalogImage coverImage,
        Integer weightGrams,
        Integer volumeMl,
        Packaging packaging,
        String originRegion,
        BigDecimal price,
        int stockQuantity,
        StockStatus stockStatus,
        boolean sellable) {}
