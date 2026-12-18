package com.kovan.shop.ordering.application;

import com.kovan.shop.notification.MailRecipient;
import com.kovan.shop.notification.NotificationApi;
import com.kovan.shop.notification.OrderProgress;
import com.kovan.shop.notification.OrderRefund;
import com.kovan.shop.ordering.OrderStatusChanged;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Mails the customer that the parcel is on its way or has arrived, or that the order was cancelled or refunded and its
 * money goes back (spec F5 §8). Stored and tried again like
 * {@link OrderConfirmationMail}, and not transactional for the same reason. Which mail it is depends on the event, not
 * on the state the order has reached by the time the mail is sent.
 */
@Component
class OrderStatusMail {

    /** Stored with every event that waits for this listener: do not change it. */
    static final String LISTENER_ID = "ordering.order-status-mail";

    private static final Logger log = LoggerFactory.getLogger(OrderStatusMail.class);

    private final OrderRepository orders;
    private final OrderMails mails;
    private final NotificationApi notifications;
    private final TransactionTemplate transaction;

    OrderStatusMail(
            OrderRepository orders, OrderMails mails, NotificationApi notifications, TransactionTemplate transaction) {
        this.orders = orders;
        this.mails = mails;
        this.notifications = notifications;
        this.transaction = transaction;
    }

    /** Everything read from the database, so that sending needs no connection. */
    private record Mail(MailRecipient recipient, OrderProgress progress, OrderRefund refund) {}

    @Async
    @TransactionalEventListener(id = LISTENER_ID)
    public void on(OrderStatusChanged event) {
        Mail mail = transaction.execute(status -> compose(event));
        if (mail == null) {
            return;
        }
        switch (event.status()) {
            case SHIPPED -> notifications.sendOrderShipped(mail.recipient(), mail.progress());
            case DELIVERED -> notifications.sendOrderDelivered(mail.recipient(), mail.progress());
            case CANCELLED -> notifications.sendOrderCancelled(mail.recipient(), mail.refund());
            case REFUNDED -> notifications.sendOrderRefunded(mail.recipient(), mail.refund());
            case PENDING_PAYMENT, PAID, PREPARING, EXPIRED -> throw new IllegalStateException("No mail for " + event);
        }
    }

    /** Null if there is nobody to send it to. */
    private Mail compose(OrderStatusChanged event) {
        Order order = orders.findById(event.orderId())
                .orElseThrow(() -> new IllegalStateException("No order " + event.orderId()));
        Optional<MailRecipient> recipient = mails.recipient(order);
        if (recipient.isEmpty()) {
            log.info("No {} mail for order {}: its account is deleted", event.status(), order.getNumber());
            return null;
        }
        return new Mail(
                recipient.get(),
                new OrderProgress(
                        order.getNumber(),
                        order.getShipment().carrier(),
                        order.getShipment().trackingNumber(),
                        mails.link(order)),
                new OrderRefund(order.getNumber(), order.getGrandTotal(), order.getPaidCardLast4(), mails.link(order)));
    }
}
