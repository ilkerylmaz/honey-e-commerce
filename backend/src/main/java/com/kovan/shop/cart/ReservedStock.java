package com.kovan.shop.cart;

import java.util.Map;
import java.util.UUID;

/**
 * What customers have reserved with an order they have not paid yet. The cart needs it, because an order takes its stock
 * at once (ADR-0005): without it a customer would see the pieces reserved for them as sold out. Declared here and
 * implemented by ordering, so that the cart does not depend on ordering (spec F4 §8).
 */
public interface ReservedStock {

    /**
     * Reads the state as committed, without locking the order.
     *
     * @return pieces by variant id in the user's pending order; empty without one
     */
    Map<UUID, Integer> quantities(UUID userId);
}
