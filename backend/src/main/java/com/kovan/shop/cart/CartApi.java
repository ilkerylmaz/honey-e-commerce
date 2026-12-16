package com.kovan.shop.cart;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The account's cart for ordering (ADR-0010, spec F4 §8). Every method needs the caller's transaction and locks the cart
 * until that ends. The cart comes after the user and before the order in the lock order (spec F4 §5.7). A user without a
 * cart has an empty one; there is nothing to lock then.
 */
public interface CartApi {

    /** Only locks, for a caller that has to lock or read an order before it knows what to do with the cart. */
    void lock(UUID userId);

    /**
     * What the customer can order now, in cart order, by the rules of spec F3 §5.1: lines that are sold out or not on
     * sale are missing, quantities are cut to the limit and to the stock. Changes nothing: the customer gets the notice
     * about a correction from the next cart request, which also stores it.
     *
     * <p>Pieces in the customer's pending order count as stock. A caller that replaces that order must call this before
     * it cancels the order, otherwise they are in neither place until the stock is given back.
     */
    List<PurchasableLine> purchasableLines(UUID userId);

    /**
     * Takes paid pieces out of the cart. A line with nothing left disappears; what the customer added since the order
     * stays. Fine if a variant is not in the cart any more.
     *
     * @param quantities ordered pieces by variant id
     */
    void removeOrdered(UUID userId, Map<UUID, Integer> quantities);
}
