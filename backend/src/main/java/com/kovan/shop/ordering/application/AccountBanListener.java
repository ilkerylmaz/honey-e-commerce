package com.kovan.shop.ordering.application;

import com.kovan.shop.identity.UserBanned;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import com.kovan.shop.ordering.domain.PaymentState;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancels the unpaid order of a banned account, in the same transaction as the ban (spec F5 §5.4). Unlike a deletion
 * ({@link AccountDeletionListener}) a ban is not refused while the result of a payment is open: that order goes its own
 * way, paid or not.
 */
@Component
class AccountBanListener {

    private static final Logger log = LoggerFactory.getLogger(AccountBanListener.class);

    private final OrderRepository orders;
    private final OrderClosing closing;

    AccountBanListener(OrderRepository orders, OrderClosing closing) {
        this.orders = orders;
        this.closing = closing;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(UserBanned event) {
        orders.lockPending(event.userId()).ifPresent(order -> {
            if (order.paymentState() == PaymentState.PROCESSING) {
                log.info("Banned user {}: order {} is being paid and stays", event.userId(), order.getNumber());
                return;
            }
            closing.cancel(order, OrderStatusReason.ACCOUNT_BANNED, event.bannedBy());
            log.info("Banned user {}: unpaid order {} cancelled", event.userId(), order.getNumber());
        });
    }
}
