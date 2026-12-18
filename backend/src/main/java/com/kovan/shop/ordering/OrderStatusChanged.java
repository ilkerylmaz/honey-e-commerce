package com.kovan.shop.ordering;

import com.kovan.shop.ordering.domain.OrderStatus;
import java.util.UUID;

/**
 * An admin moved an order on, and its customer is told (spec F5 §8). Published in the transaction of the change, for
 * SHIPPED, DELIVERED, REFUNDED and the CANCELLED of a paid order. Stored like {@link OrderPaid}, under this class name: do not rename it.
 *
 * @param status the new one; the order may have moved on since
 */
public record OrderStatusChanged(UUID orderId, OrderStatus status) {}
