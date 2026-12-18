package com.kovan.shop.ordering.domain;

import com.kovan.shop.ordering.OrderStatus;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Which orders an admin wants to see (spec F5 §5.1). All conditions have to be met.
 *
 * @param statuses empty for all but the orders that were closed without a payment
 * @param from first day an order was placed on, in Istanbul; null for no limit
 * @param to last day, included; null for no limit
 * @param userId the customer; null for all
 * @param refundOpen true for only those with an open refund
 * @param q part of the order number or of the recipient's name; null for all
 */
public record AdminOrderFilter(
        Set<OrderStatus> statuses, LocalDate from, LocalDate to, UUID userId, boolean refundOpen, String q) {

    public AdminOrderFilter {
        statuses = Set.copyOf(statuses);
    }

    /** The searched text is usually a name. */
    @Override
    public String toString() {
        return "AdminOrderFilter[statuses=" + statuses + ", from=" + from + ", to=" + to + ", userId=" + userId
                + ", refundOpen=" + refundOpen + "]";
    }
}
