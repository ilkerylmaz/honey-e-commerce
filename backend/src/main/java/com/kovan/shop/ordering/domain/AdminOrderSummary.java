package com.kovan.shop.ordering.domain;

import com.kovan.shop.ordering.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * An order in the admin's list.
 *
 * @param recipientName of the shipping address
 * @param itemCount sum of the quantities
 * @param refundOpen whether its money is on its way back and the result is open
 */
public record AdminOrderSummary(
        String number,
        Instant placedAt,
        OrderStatus status,
        String recipientName,
        int itemCount,
        BigDecimal grandTotal,
        boolean refundOpen) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "AdminOrderSummary[number=" + number + "]";
    }
}
