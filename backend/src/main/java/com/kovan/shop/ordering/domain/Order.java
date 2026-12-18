package com.kovan.shop.ordering.domain;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.PaidCard;
import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.ordering.RefundPurpose;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.http.HttpStatus;

/**
 * A customer's order (spec F4 §4.1, §6). Everything about what was bought, for how much and where it goes is a copy made
 * when the order was placed. The status only changes through the methods below, which follow {@link OrderStatus} and
 * write the history. Whoever changes an order holds its row lock and moves the stock in the same transaction.
 */
@Entity
@Table(name = "orders")
public class Order {

    private static final String TRY = "TRY";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_number", nullable = false, length = 20, updatable = false)
    private String number;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(name = "shipping_fee", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal shippingFee;

    @Column(name = "tax_total", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal taxTotal;

    @Column(name = "grand_total", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal grandTotal;

    @Column(name = "shipping_tax_rate", nullable = false, updatable = false)
    private short shippingTaxRate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "shipping_address", nullable = false, updatable = false)
    private OrderAddress shippingAddress;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "billing_address", nullable = false, updatable = false)
    private OrderAddress billingAddress;

    @Column(name = "customer_note", length = 500, updatable = false)
    private String customerNote;

    @Column(name = "checkout_key", nullable = false, updatable = false)
    private UUID checkoutKey;

    @Column(name = "checkout_request_hash", nullable = false, length = 64, updatable = false)
    private String checkoutRequestHash;

    @Column(name = "placed_at", nullable = false, updatable = false)
    private Instant placedAt;

    @Column(name = "reserved_until", nullable = false, updatable = false)
    private Instant reservedUntil;

    @Column(name = "capture_started_at")
    private Instant captureStartedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "shipping_carrier", length = Shipment.MAX_LENGTH)
    private String shippingCarrier;

    @Column(name = "tracking_number", length = Shipment.MAX_LENGTH)
    private String trackingNumber;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "refund_started_at")
    private Instant refundStartedAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_payment_failure", length = 40)
    private PaymentFailure lastPaymentFailure;

    @Column(name = "paid_card_last4", length = 4)
    private String paidCardLast4;

    @Column(name = "paid_card_association", length = 40)
    private String paidCardAssociation;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<OrderItem> items = new ArrayList<>();

    /** Only added to; see the order_status_history table. */
    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("createdAt")
    private List<OrderStatusChange> history = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("documentType")
    private List<LegalAcceptance> legalAcceptances = new ArrayList<>();

    protected Order() {}

    /**
     * The facts of a new order apart from its lines and amounts.
     *
     * @param customerNote may be null
     * @param checkoutKey the checkout's idempotency key
     * @param requestHash the checkout's request, see {@link #wasPlacedWith}
     * @param reservedUntil after {@code placedAt}
     */
    public record Placement(
            String number,
            UUID userId,
            OrderAddress shippingAddress,
            OrderAddress billingAddress,
            String customerNote,
            UUID checkoutKey,
            String requestHash,
            Instant placedAt,
            Instant reservedUntil) {}

    /** A new order waiting for its payment. */
    public Order(Placement placement, List<PurchasableLine> lines, OrderTotals totals) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("An order needs at least one line");
        }
        this.number = Objects.requireNonNull(placement.number());
        this.userId = Objects.requireNonNull(placement.userId());
        this.currency = TRY;
        this.subtotal = totals.subtotal();
        this.shippingFee = totals.shippingFee();
        this.shippingTaxRate = (short) totals.shippingTaxRate();
        this.taxTotal = totals.taxTotal();
        this.grandTotal = totals.grandTotal();
        this.shippingAddress = Objects.requireNonNull(placement.shippingAddress());
        this.billingAddress = Objects.requireNonNull(placement.billingAddress());
        this.customerNote = placement.customerNote();
        this.checkoutKey = Objects.requireNonNull(placement.checkoutKey());
        this.checkoutRequestHash = Objects.requireNonNull(placement.requestHash());
        this.placedAt = Objects.requireNonNull(placement.placedAt());
        this.reservedUntil = Objects.requireNonNull(placement.reservedUntil());
        for (PurchasableLine line : lines) {
            items.add(new OrderItem(this, items.size() + 1, line));
        }
        this.status = OrderStatus.PENDING_PAYMENT;
        history.add(new OrderStatusChange(this, null, status, null, userId, placedAt));
    }

    /** Records that the customer accepted a legal text when placing the order. */
    public void accepted(LegalDocumentType document, String documentVersion, InetAddress ip) {
        legalAcceptances.add(new LegalAcceptance(this, document, documentVersion, ip, placedAt));
    }

    /** Whether the same checkout request created this order. */
    public boolean wasPlacedWith(String requestHash) {
        return checkoutRequestHash.equals(requestHash);
    }

    /**
     * Gives up an order that is not paid. Its stock has to go back.
     *
     * @throws DomainException 409 PAYMENT_IN_PROGRESS while the result of a payment is open, 409
     *     ORDER_INVALID_TRANSITION if the order is not waiting for a payment any more
     */
    public void cancelUnpaid(OrderStatusReason reason, UUID changedBy, Instant now) {
        requireUnpaid();
        transitionTo(OrderStatus.CANCELLED, reason, changedBy, now);
        cancelledAt = now;
    }

    /** The time to pay is over. Its stock has to go back. Throws like {@link #cancelUnpaid}. */
    public void expire(Instant now) {
        requireUnpaid();
        transitionTo(OrderStatus.EXPIRED, OrderStatusReason.RESERVATION_EXPIRED, null, now);
    }

    /**
     * A new payment attempt starts. Nothing is charged yet, so the order may still expire or be cancelled meanwhile.
     *
     * @throws DomainException 409 PAYMENT_IN_PROGRESS while the result of a payment is open, 409 ORDER_NOT_PAYABLE if
     *     the order is not waiting for a payment or its time is over
     */
    public void beginPayment(Instant now) {
        if (status == OrderStatus.PENDING_PAYMENT && captureStartedAt != null) {
            throw new DomainException(ErrorCodes.PAYMENT_IN_PROGRESS, HttpStatus.CONFLICT);
        }
        if (!isPayable(now)) {
            throw new DomainException(ErrorCodes.ORDER_NOT_PAYABLE, HttpStatus.CONFLICT);
        }
        lastPaymentFailure = null;
    }

    /**
     * The card is about to be charged: until {@link #markPaid} or {@link #paymentFailed} the order neither expires nor
     * can be cancelled.
     *
     * @return false, and nothing changes, if the order can not be paid any more
     */
    public boolean startCapture(Instant now) {
        if (!isPayable(now)) {
            return false;
        }
        captureStartedAt = now;
        return true;
    }

    /** The overdue order is not payable even if the expiry job has not come by yet (spec F4 §5.6). */
    private boolean isPayable(Instant now) {
        return status == OrderStatus.PENDING_PAYMENT && captureStartedAt == null && !now.isAfter(reservedUntil);
    }

    /** The card was charged. Only after {@link #startCapture}; how long that took does not matter. */
    public void markPaid(PaidCard card, Instant now) {
        if (captureStartedAt == null) {
            throw new IllegalStateException("Order " + number + " was not being paid");
        }
        transitionTo(OrderStatus.PAID, null, null, now);
        paidAt = now;
        paidCardLast4 = card.last4();
        paidCardAssociation = card.association();
        lastPaymentFailure = null;
    }

    /**
     * The card was not charged. The order can be paid, cancelled and expire again. An order that does not wait for a
     * payment stays as it is.
     *
     * @param failure may be null
     */
    public void paymentFailed(PaymentFailure failure) {
        if (status == OrderStatus.PENDING_PAYMENT) {
            captureStartedAt = null;
            lastPaymentFailure = failure;
        }
    }

    /**
     * The shop starts to pack the paid order.
     *
     * @throws DomainException like the steps below: 409 ORDER_INVALID_TRANSITION if it is not this order's next step,
     *     409 REFUND_IN_PROGRESS while a refund is open
     */
    public void prepare(UUID admin, Instant now) {
        transitionTo(OrderStatus.PREPARING, null, admin, now);
    }

    /** The parcel was handed to the carrier. */
    public void ship(Shipment shipment, UUID admin, Instant now) {
        transitionTo(OrderStatus.SHIPPED, null, admin, now);
        shippedAt = now;
        setShipment(shipment);
    }

    /** Replaces the carrier and the tracking number while the parcel is on its way; leaves no trace in the history. */
    public void correctShipment(Shipment shipment) {
        if (status != OrderStatus.SHIPPED) {
            throw new DomainException(ErrorCodes.ORDER_INVALID_TRANSITION, HttpStatus.CONFLICT);
        }
        setShipment(shipment);
    }

    /** The customer has the parcel. */
    public void deliver(UUID admin, Instant now) {
        transitionTo(OrderStatus.DELIVERED, null, admin, now);
        deliveredAt = now;
    }

    /**
     * The money is about to go back: until {@link #finishRefund} or {@link #refundFailed} the order can not be moved on.
     *
     * @throws DomainException 409 ORDER_INVALID_TRANSITION if the order is not paid or not in a state for this purpose,
     *     409 REFUND_IN_PROGRESS while another refund is open
     */
    public void startRefund(RefundPurpose purpose, Instant now) {
        OrderStatus end = switch (purpose) {
            case CANCELLATION -> OrderStatus.CANCELLED;
            case RETURN -> OrderStatus.REFUNDED;
        };
        // An unpaid order can be cancelled as well, but there is nothing to refund.
        if (paidAt == null || !status.canTransitionTo(end)) {
            throw new DomainException(ErrorCodes.ORDER_INVALID_TRANSITION, HttpStatus.CONFLICT);
        }
        requireNoRefund();
        refundStartedAt = now;
    }

    /** All the money went back, or surely will. Only after {@link #startRefund}. */
    public void finishRefund(UUID admin, Instant now) {
        requireRefund();
        refundStartedAt = null;
        if (status == OrderStatus.DELIVERED) {
            transitionTo(OrderStatus.REFUNDED, OrderStatusReason.ADMIN, admin, now);
        } else {
            transitionTo(OrderStatus.CANCELLED, OrderStatusReason.ADMIN, admin, now);
            cancelledAt = now;
        }
        refundedAt = now;
    }

    /** No money went back: the order goes on as if nothing had happened. Only after {@link #startRefund}. */
    public void refundFailed() {
        requireRefund();
        refundStartedAt = null;
    }

    private void requireRefund() {
        if (refundStartedAt == null) {
            throw new IllegalStateException("Order " + number + " has no open refund");
        }
    }

    private void requireNoRefund() {
        if (refundStartedAt != null) {
            throw new DomainException(ErrorCodes.REFUND_IN_PROGRESS, HttpStatus.CONFLICT);
        }
    }

    private void setShipment(Shipment shipment) {
        shippingCarrier = shipment.carrier();
        trackingNumber = shipment.trackingNumber();
    }

    private void requireUnpaid() {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new DomainException(ErrorCodes.ORDER_INVALID_TRANSITION, HttpStatus.CONFLICT);
        }
        if (captureStartedAt != null) {
            throw new DomainException(ErrorCodes.PAYMENT_IN_PROGRESS, HttpStatus.CONFLICT);
        }
    }

    private void transitionTo(OrderStatus next, OrderStatusReason reason, UUID changedBy, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new DomainException(ErrorCodes.ORDER_INVALID_TRANSITION, HttpStatus.CONFLICT);
        }
        requireNoRefund();
        history.add(new OrderStatusChange(this, status, next, reason, changedBy, now));
        status = next;
    }

    /** Ordered pieces by variant id. */
    public Map<UUID, Integer> quantities() {
        return items.stream().collect(Collectors.toMap(OrderItem::getVariantId, OrderItem::getQuantity));
    }

    public PaymentState paymentState() {
        if (paidAt != null) {
            return PaymentState.PAID;
        }
        if (status != OrderStatus.PENDING_PAYMENT) {
            return PaymentState.CLOSED;
        }
        return captureStartedAt == null ? PaymentState.AWAITING : PaymentState.PROCESSING;
    }

    public UUID getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public UUID getUserId() {
        return userId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getShippingFee() {
        return shippingFee;
    }

    public BigDecimal getTaxTotal() {
        return taxTotal;
    }

    public BigDecimal getGrandTotal() {
        return grandTotal;
    }

    public OrderAddress getShippingAddress() {
        return shippingAddress;
    }

    public OrderAddress getBillingAddress() {
        return billingAddress;
    }

    /** May be null. */
    public String getCustomerNote() {
        return customerNote;
    }

    public Instant getPlacedAt() {
        return placedAt;
    }

    public Instant getReservedUntil() {
        return reservedUntil;
    }

    /** Null unless paid. */
    public Instant getPaidAt() {
        return paidAt;
    }

    /** Null until the order is shipped. */
    public Instant getShippedAt() {
        return shippedAt;
    }

    /** Null until the order is delivered. */
    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    /** Whether the money is on its way back and nobody knows yet how that ends. Not for the customer. */
    public boolean isRefundOpen() {
        return refundStartedAt != null;
    }

    /** Null unless the money of a paid order went back. */
    public Instant getRefundedAt() {
        return refundedAt;
    }

    /** Empty until the order is shipped, and if the admin entered nothing. */
    public Shipment getShipment() {
        return new Shipment(shippingCarrier, trackingNumber);
    }

    /** Why the last attempt failed. Null if none did, or if another one has started since. */
    public PaymentFailure getLastPaymentFailure() {
        return lastPaymentFailure;
    }

    /** Null unless paid. */
    public String getPaidCardLast4() {
        return paidCardLast4;
    }

    /** Null unless paid. */
    public String getPaidCardAssociation() {
        return paidCardAssociation;
    }

    /** In the order of the cart. */
    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    /** Oldest first. */
    public List<OrderStatusChange> getHistory() {
        return Collections.unmodifiableList(history);
    }

    public List<LegalAcceptance> getLegalAcceptances() {
        return Collections.unmodifiableList(legalAcceptances);
    }
}
