package com.kovan.shop.catalog;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * What the catalog offers to other modules (ADR-0010, spec F3 §8). Every method runs one SQL statement whatever the
 * number of ids, none for no ids. Results come in no particular order and without duplicates; unknown ids are left out.
 */
public interface CatalogApi {

    /** The variants with these ids, sellable or not ({@link VariantSnapshot#sellable}). */
    List<VariantSnapshot> variants(Collection<UUID> variantIds);

    /** The sellable ones among these products. */
    List<ProductCard> productCards(Collection<UUID> productIds);

    /** Whether the product is active, in an active category and has an active variant. Stock does not matter. */
    boolean isSellableProduct(UUID productId);
}
