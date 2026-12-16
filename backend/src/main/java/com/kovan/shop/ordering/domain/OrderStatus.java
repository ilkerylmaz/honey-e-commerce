package com.kovan.shop.ordering.domain;

import java.util.EnumSet;
import java.util.Set;

/** The states of an order and the only ways between them (spec F4 §6). Stored by name. */
public enum OrderStatus {
    /** Its stock is reserved, for a limited time. */
    PENDING_PAYMENT,
    PAID,
    PREPARING,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    /** Not paid in time. */
    EXPIRED,
    REFUNDED;

    public boolean canTransitionTo(OrderStatus next) {
        return successors().contains(next);
    }

    private Set<OrderStatus> successors() {
        return switch (this) {
            case PENDING_PAYMENT -> EnumSet.of(PAID, EXPIRED, CANCELLED);
            case PAID -> EnumSet.of(PREPARING, CANCELLED);
            case PREPARING -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED -> EnumSet.of(DELIVERED);
            case DELIVERED -> EnumSet.of(REFUNDED);
            case CANCELLED, EXPIRED, REFUNDED -> EnumSet.noneOf(OrderStatus.class);
        };
    }
}
