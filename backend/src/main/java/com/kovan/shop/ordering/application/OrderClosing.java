package com.kovan.shop.ordering.application;

import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Closes an unpaid order and gives its stock back, both in the caller's transaction. The caller has locked the order
 * and locks nothing but variants afterwards. A replaced order is not closed here: checkout settles the stock of both
 * orders in one step ({@link CheckoutService}).
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class OrderClosing {

    private final OrderRepository orders;
    private final CatalogApi catalog;
    private final Clock clock;

    OrderClosing(OrderRepository orders, CatalogApi catalog, Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.clock = clock;
    }

    /** See {@link Order#cancelUnpaid}. */
    public void cancel(Order order, OrderStatusReason reason, UUID changedBy) {
        order.cancelUnpaid(reason, changedBy, clock.instant());
        giveBack(order);
    }

    /** See {@link Order#expire}. */
    public void expire(Order order) {
        order.expire(clock.instant());
        giveBack(order);
    }

    /** The order first, so that a change the database refuses never reaches the stock. */
    private void giveBack(Order order) {
        orders.flush();
        catalog.changeStock(order.quantities());
    }
}
