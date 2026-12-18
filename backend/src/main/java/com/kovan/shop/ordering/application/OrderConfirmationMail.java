package com.kovan.shop.ordering.application;

import com.kovan.shop.notification.MailRecipient;
import com.kovan.shop.notification.NotificationApi;
import com.kovan.shop.notification.OrderConfirmation;
import com.kovan.shop.ordering.OrderPaid;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderAddress;
import com.kovan.shop.ordering.domain.OrderItem;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Mails the customer that the order was paid (spec F4 §8). The event is stored with the payment and is done only when
 * this listener returns; after an exception, or if the application stops meanwhile, it comes again (see
 * EventPublicationMaintenance). So the mail is not lost while the mail server is down, and in rare cases sent twice.
 *
 * <p>Not transactional itself: no database connection waits for the mail server.
 */
@Component
class OrderConfirmationMail {

    /** Stored with every event that waits for this listener: do not change it. */
    static final String LISTENER_ID = "ordering.order-confirmation-mail";

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmationMail.class);

    private final OrderRepository orders;
    private final OrderMails mails;
    private final NotificationApi notifications;
    private final TransactionTemplate transaction;

    OrderConfirmationMail(
            OrderRepository orders, OrderMails mails, NotificationApi notifications, TransactionTemplate transaction) {
        this.orders = orders;
        this.mails = mails;
        this.notifications = notifications;
        this.transaction = transaction;
    }

    private record Mail(MailRecipient recipient, OrderConfirmation order) {}

    @Async
    @TransactionalEventListener(id = LISTENER_ID)
    public void on(OrderPaid event) {
        Mail mail = transaction.execute(status -> compose(event.orderId()));
        if (mail != null) {
            notifications.sendOrderConfirmation(mail.recipient(), mail.order());
        }
    }

    /** Null if there is nobody to send it to. */
    private Mail compose(UUID orderId) {
        Order order = orders.findById(orderId).orElseThrow(() -> new IllegalStateException("No order " + orderId));
        Optional<MailRecipient> recipient = mails.recipient(order);
        if (recipient.isEmpty()) {
            log.info("No confirmation mail for order {}: its account is deleted", order.getNumber());
            return null;
        }
        return new Mail(recipient.get(), confirmation(order));
    }

    private OrderConfirmation confirmation(Order order) {
        OrderAddress address = order.getShippingAddress();
        return new OrderConfirmation(
                order.getNumber(),
                order.getItems().stream().map(OrderConfirmationMail::line).toList(),
                order.getSubtotal(),
                order.getShippingFee(),
                order.getGrandTotal(),
                order.getTaxTotal(),
                new OrderConfirmation.Address(
                        address.fullName(),
                        address.addressLine(),
                        address.districtName(),
                        address.cityName(),
                        address.postalCode()),
                mails.link(order));
    }

    private static OrderConfirmation.Line line(OrderItem item) {
        return new OrderConfirmation.Line(
                item.getProductName(),
                item.getWeightGrams(),
                item.getVolumeMl(),
                item.getPackaging() == null ? null : item.getPackaging().name(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getLineTotal());
    }
}
