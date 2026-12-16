package com.kovan.shop.ordering;

import java.util.UUID;

/**
 * An order was paid. Published in the transaction that marks it as paid, and stored with it for every
 * {@code @TransactionalEventListener} (event publication registry, spec F4 §8). Carries no personal data.
 *
 * <p>Stored as JSON under this class name: after a rename, events that still wait for their listener are lost.
 */
public record OrderPaid(UUID orderId) {}
