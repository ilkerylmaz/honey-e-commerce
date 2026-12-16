package com.kovan.shop.ordering.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderStatus;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import com.kovan.shop.ordering.domain.OrderSummary;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A customer's own orders (spec F4 §5). Another customer's order answers 404 RESOURCE_NOT_FOUND, like no order. */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final OrderClosing closing;
    private final OrderViews views;

    OrderService(OrderRepository orders, OrderClosing closing, OrderViews views) {
        this.orders = orders;
        this.closing = closing;
        this.views = views;
    }

    /** Newest first, without orders that were closed unpaid. */
    @Transactional(readOnly = true)
    public Page<OrderSummary> list(UUID userId, int page, int size) {
        return orders.findSummaries(userId, PageRequest.of(page, size));
    }

    /** Any of the user's orders, also one that was closed unpaid. */
    @Transactional(readOnly = true)
    public OrderView get(UUID userId, String number) {
        return views.of(orders.findByUserIdAndNumber(userId, number).orElseThrow(OrderService::notFound));
    }

    /**
     * Gives up an unpaid order and gives its stock back. Does nothing if it is cancelled already.
     *
     * @throws DomainException 409 PAYMENT_IN_PROGRESS while the result of a payment is open, 409
     *     ORDER_INVALID_TRANSITION if the order is paid or has expired
     */
    @Transactional
    public OrderView cancel(UUID userId, String number) {
        Order order = orders.lockByNumber(userId, number).orElseThrow(OrderService::notFound);
        if (order.getStatus() != OrderStatus.CANCELLED) {
            closing.cancel(order, OrderStatusReason.CUSTOMER, userId);
            log.info("Order {} cancelled by its customer", order.getNumber());
        }
        return views.of(order);
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }
}
