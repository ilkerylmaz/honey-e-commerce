package com.kovan.shop.ordering.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An order in the admin's list.
 *
 * @param recipientName of the shipping address
 * @param itemCount sum of the quantities
 */
public record AdminOrderSummary(
        String number,
        Instant placedAt,
        OrderStatus status,
        String recipientName,
        int itemCount,
        BigDecimal grandTotal) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "AdminOrderSummary[number=" + number + "]";
    }
}
