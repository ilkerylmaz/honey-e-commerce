package com.kovan.shop.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** What was charged for one item of the basket; the provider refunds by its number. Never changes. */
@Entity
@Table(name = "payment_transactions")
class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @Column(name = "order_item_id", updatable = false)
    private UUID orderItemId;

    @Column(name = "provider_transaction_id", nullable = false, length = 64, updatable = false)
    private String providerTransactionId;

    @Column(name = "paid_price", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal paidPrice;

    protected PaymentTransaction() {}

    /** @param orderItemId null for shipping */
    PaymentTransaction(Payment payment, UUID orderItemId, String providerTransactionId, BigDecimal paidPrice) {
        this.payment = payment;
        this.orderItemId = orderItemId;
        this.providerTransactionId = providerTransactionId;
        this.paidPrice = paidPrice;
    }

    /** Null for shipping. */
    UUID getOrderItemId() {
        return orderItemId;
    }

    String getProviderTransactionId() {
        return providerTransactionId;
    }

    BigDecimal getPaidPrice() {
        return paidPrice;
    }
}
