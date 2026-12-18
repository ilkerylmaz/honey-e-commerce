package com.kovan.shop.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** One charged item of a refund that is asked for item by item. Changes only through its {@link Refund}. */
@Entity
@Table(name = "refund_items")
public class RefundItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "refund_id", nullable = false, updatable = false)
    private Refund refund;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_transaction_id", nullable = false, updatable = false)
    private PaymentTransaction transaction;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundItemStatus status;

    @Column(name = "provider_ref", length = Refund.MAX_PROVIDER_REF)
    private String providerRef;

    @Column(name = "provider_error_code", length = Refund.MAX_PROVIDER_ERROR_CODE)
    private String providerErrorCode;

    protected RefundItem() {}

    RefundItem(Refund refund, PaymentTransaction transaction) {
        this.refund = refund;
        this.transaction = transaction;
        this.amount = transaction.getPaidPrice();
        this.status = RefundItemStatus.PENDING;
    }

    void become(RefundItemStatus next, String errorCode) {
        status = next;
        providerErrorCode = errorCode;
    }

    void succeed(String reference) {
        become(RefundItemStatus.SUCCEEDED, null);
        providerRef = reference;
    }

    UUID getId() {
        return id;
    }

    /** Null for shipping. */
    public UUID getOrderItemId() {
        return transaction.getOrderItemId();
    }

    /** The provider's number of what was charged for the item. */
    public String getProviderTransactionId() {
        return transaction.getProviderTransactionId();
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public RefundItemStatus getStatus() {
        return status;
    }

    /** May be null. */
    public String getProviderRef() {
        return providerRef;
    }

    /** Of the last request; null if it gave none. */
    public String getProviderErrorCode() {
        return providerErrorCode;
    }
}
