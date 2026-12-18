package com.kovan.shop.payment.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One attempt to pay an order (spec F4 §4.2, §5.3). Whoever changes it holds the lock of the order and then of this row
 * (§5.7). Has nothing of the card but its last four digits and its brand.
 */
@Entity
@Table(name = "payments")
public class Payment {

    private static final int MAX_CARD_TEXT = 40;
    private static final int MAX_PROVIDER_ERROR_CODE = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "attempt_no", nullable = false, updatable = false)
    private int attemptNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private PaymentProvider provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private UUID idempotencyKey;

    @Column(name = "conversation_id", nullable = false, length = 40, updatable = false)
    private String conversationId;

    @Column(name = "provider_payment_id", length = 64)
    private String providerPaymentId;

    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @Column(name = "card_association", length = MAX_CARD_TEXT)
    private String cardAssociation;

    @Column(name = "card_family", length = MAX_CARD_TEXT)
    private String cardFamily;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_code", length = 40)
    private FailureCode failureCode;

    @Column(name = "provider_error_code", length = MAX_PROVIDER_ERROR_CODE)
    private String providerErrorCode;

    @Column(name = "authorizing_at")
    private Instant authorizingAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.PERSIST)
    private List<PaymentTransaction> transactions = new ArrayList<>();

    protected Payment() {}

    /** @param attemptNo counts the attempts of the order from 1 */
    public Payment(
            UUID orderId,
            String orderNumber,
            int attemptNo,
            PaymentProvider provider,
            BigDecimal amount,
            String currency,
            UUID idempotencyKey,
            String cardLast4,
            Instant now) {
        this.orderId = Objects.requireNonNull(orderId);
        this.attemptNo = attemptNo;
        this.provider = Objects.requireNonNull(provider);
        this.status = PaymentStatus.INITIATED;
        this.amount = Objects.requireNonNull(amount);
        this.currency = Objects.requireNonNull(currency);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.conversationId = orderNumber + "-" + attemptNo;
        this.cardLast4 = cardLast4;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** The order's number inside a {@link #getConversationId() conversation id}. */
    public static String orderNumber(String conversationId) {
        return conversationId.substring(0, conversationId.lastIndexOf('-'));
    }

    /** The provider has prepared the 3D Secure step. */
    public void awaitThreeDs(String providerPaymentId, Instant now) {
        transitionTo(PaymentStatus.THREEDS_PENDING, now);
        this.providerPaymentId = Objects.requireNonNull(providerPaymentId);
    }

    /** The provider is told to charge the card right after this is committed. */
    public void authorize(Instant now) {
        transitionTo(PaymentStatus.AUTHORIZING, now);
        authorizingAt = now;
    }

    /**
     * The card was charged.
     *
     * @param association may be null, like {@code family}
     */
    public void succeed(String association, String family, Instant now) {
        transitionTo(PaymentStatus.SUCCEEDED, now);
        cardAssociation = cut(association, MAX_CARD_TEXT);
        cardFamily = cut(family, MAX_CARD_TEXT);
        completedAt = now;
    }

    /** Part of a successful payment. @param orderItemId null for shipping */
    public void charged(UUID orderItemId, String providerTransactionId, BigDecimal paidPrice) {
        transactions.add(new PaymentTransaction(this, orderItemId, providerTransactionId, paidPrice));
    }

    /** The card was not charged. @param providerErrorCode may be null */
    public void fail(FailureCode code, String providerErrorCode, Instant now) {
        transitionTo(PaymentStatus.FAILED, now);
        this.failureCode = Objects.requireNonNull(code);
        this.providerErrorCode = cut(providerErrorCode, MAX_PROVIDER_ERROR_CODE);
        this.completedAt = now;
    }

    private void transitionTo(PaymentStatus next, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new IllegalStateException("Payment " + conversationId + " cannot go from " + status + " to " + next);
        }
        status = next;
        updatedAt = now;
    }

    /** Text of the provider for information only: too long a one must not keep a payment from being recorded. */
    private static String cut(String text, int length) {
        return text == null || text.length() <= length ? text : text.substring(0, length);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    /** 1, 2, ... within the order. */
    public int getAttemptNo() {
        return attemptNo;
    }

    public PaymentProvider getProvider() {
        return provider;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getConversationId() {
        return conversationId;
    }

    /** Null until the 3D Secure step is prepared. */
    public String getProviderPaymentId() {
        return providerPaymentId;
    }

    public String getCardLast4() {
        return cardLast4;
    }

    /** Null unless paid. */
    public String getCardAssociation() {
        return cardAssociation;
    }

    /** Null unless failed. */
    public FailureCode getFailureCode() {
        return failureCode;
    }

    /** The provider's own code; null if it gave none. */
    public String getProviderErrorCode() {
        return providerErrorCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Null until it has succeeded or failed. */
    public Instant getCompletedAt() {
        return completedAt;
    }

    /** What was charged, item by item. Empty unless paid. */
    List<PaymentTransaction> getTransactions() {
        return Collections.unmodifiableList(transactions);
    }

    /** Null unless the provider was or is told to charge the card. */
    public Instant getAuthorizingAt() {
        return authorizingAt;
    }
}
