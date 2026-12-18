package com.kovan.shop.ordering;

import com.kovan.shop.common.domain.DomainException;
import java.util.Set;
import java.util.UUID;

/**
 * Orders for the payment module (ADR-0010, spec F4 §5.4, §5.5, §8). Every method needs the caller's transaction, and
 * the locks it takes last until that ends. Payments come after the order in the lock order (§5.7): a caller locks its
 * payment only after {@link #beginPayment} or {@link #lock}.
 */
public interface OrderingApi {

    /**
     * Locks the customer and the order for a new payment attempt. The reason why an earlier attempt failed is forgotten.
     *
     * @throws DomainException 401 or 403 for a closed account, 404 RESOURCE_NOT_FOUND if it is not an order of this
     *     customer, 409 PAYMENT_IN_PROGRESS while the result of a payment is open, 409 ORDER_NOT_PAYABLE if the order
     *     does not wait for a payment or its time is over
     */
    PayableOrder beginPayment(UUID userId, String number);

    /** Locks the customer's cart and the order, which the methods below need. */
    void lock(UUID orderId);

    /**
     * Call it before the provider is told to charge the card. From then on the order neither expires nor can be
     * cancelled or paid by another attempt, until {@link #paid} or {@link #paymentFailed}.
     *
     * @return false if the order can not be paid any more: the card must not be charged then
     */
    boolean startCapture(UUID orderId);

    /**
     * The card was charged. The ordered pieces leave the customer's cart.
     *
     * @return the ids of the order's items
     */
    Set<UUID> paid(UUID orderId, PaidCard card);

    /**
     * The card was not charged. An order that still waits for its payment can be paid again, as long as its time is not
     * over.
     *
     * @param failure what the customer is told; null if there is nothing to tell
     */
    void paymentFailed(UUID orderId, PaymentFailure failure);

    // --- refunds (spec F5 §5.3): they lock the order, neither its customer nor the cart ---

    /**
     * The order with this number, whosever it is: only for admins. Locks nothing.
     *
     * @throws DomainException 404 RESOURCE_NOT_FOUND
     */
    UUID orderId(String number);

    /** Locks the order alone. Comes before the payment and the refund. */
    void lockForRefund(UUID orderId);

    /**
     * Call it before the provider is told to give the money back. From then on the order can not be moved on, until
     * {@link #refunded} or {@link #refundFailed}.
     *
     * @throws DomainException 409 ORDER_INVALID_TRANSITION if the order is not in a state for this purpose, 409
     *     REFUND_IN_PROGRESS while another refund is open
     */
    void startRefund(UUID orderId, RefundPurpose purpose);

    /**
     * All the money went back: the order is cancelled or refunded, and the customer gets a mail.
     *
     * @param restock whether the ordered pieces go back into stock; locks their variants
     */
    void refunded(UUID orderId, UUID admin, boolean restock);

    /** No money went back: the order can be moved on again. */
    void refundFailed(UUID orderId);
}
