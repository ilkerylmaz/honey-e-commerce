package com.kovan.shop.ordering.domain;

import com.kovan.shop.ordering.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * An order in the customer's list.
 *
 * @param itemCount sum of the quantities
 */
public record OrderSummary(
        String number, Instant placedAt, OrderStatus status, BigDecimal grandTotal, long itemCount) {}
