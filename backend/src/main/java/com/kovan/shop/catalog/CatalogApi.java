package com.kovan.shop.catalog;

import com.kovan.shop.common.domain.DomainException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the catalog offers to other modules (ADR-0010, spec F3 §8, F4 §8). Every read by id runs one SQL statement whatever the
 * number of ids, none for no ids. Results come in no particular order and without duplicates; unknown ids are left out.
 */
public interface CatalogApi {

    /** The variants with these ids, sellable or not ({@link VariantSnapshot#sellable}). */
    List<VariantSnapshot> variants(Collection<UUID> variantIds);

    /** Like {@link #variants}, by SKU. For the sample orders of a developer's database (spec F6 §9). */
    List<VariantSnapshot> variantsBySku(Collection<String> skus);

    /** The sellable ones among these products. */
    List<ProductCard> productCards(Collection<UUID> productIds);

    /** Whether the product is active, in an active category and has an active variant. Stock does not matter. */
    boolean isSellableProduct(UUID productId);

    /**
     * The variants on sale that are running out (spec F5 §5.6): two SQL statements.
     *
     * @param limit the most variants to list
     */
    LowStock lowStock(int limit);

    /**
     * Takes stock for an order or gives it back (ADR-0005), all of it or nothing: needs the caller's transaction and
     * marks it for rollback when it fails. The variants stay locked until that transaction ends. They are always locked
     * in the same order, so an order must pass all its variants in one call; two calls could deadlock with another
     * order. Whether a variant is on sale does not matter.
     *
     * @param changes net change by variant id: negative takes, positive gives back, 0 does nothing
     * @throws DomainException 409 CART_ITEM_OUT_OF_STOCK if a variant has less than is to be taken
     */
    void changeStock(Map<UUID, Integer> changes);
}
