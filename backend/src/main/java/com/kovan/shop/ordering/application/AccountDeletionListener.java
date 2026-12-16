package com.kovan.shop.ordering.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.identity.UserDeleted;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancels the unpaid order of a deleted account, in the same transaction as the deletion (spec F4 §8). Other orders
 * stay with their copies of name and address: they are business records. Runs last, after the cart's listener, because
 * the cart is locked before the order (§5.7).
 */
@Component
class AccountDeletionListener {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionListener.class);

    private final OrderRepository orders;
    private final OrderClosing closing;

    AccountDeletionListener(OrderRepository orders, OrderClosing closing) {
        this.orders = orders;
        this.closing = closing;
    }

    /** @throws DomainException 409 PAYMENT_IN_PROGRESS, which refuses the deletion, while a payment's result is open */
    @EventListener
    @Order(Ordered.LOWEST_PRECEDENCE)
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(UserDeleted event) {
        orders.lockPending(event.userId()).ifPresent(order -> {
            closing.cancel(order, OrderStatusReason.ACCOUNT_DELETED, event.userId());
            log.info("Deleted user {}: unpaid order {} cancelled", event.userId(), order.getNumber());
        });
    }
}
