package com.kovan.shop.ordering.domain;

import com.kovan.shop.ordering.OrderStatus;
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
import java.time.Instant;
import java.util.UUID;

/** One step in the life of an order (spec F4 §6). Written by {@link Order} with every transition, never changed. */
@Entity
@Table(name = "order_status_history")
public class OrderStatusChange {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20, updatable = false)
    private OrderStatus from;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20, updatable = false)
    private OrderStatus to;

    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;

    @Enumerated(EnumType.STRING)
    @Column(length = 40, updatable = false)
    private OrderStatusReason reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderStatusChange() {}

    /**
     * @param from null for the first state
     * @param reason may be null
     * @param changedBy null if the system did it
     */
    OrderStatusChange(
            Order order, OrderStatus from, OrderStatus to, OrderStatusReason reason, UUID changedBy, Instant now) {
        this.order = order;
        this.from = from;
        this.to = to;
        this.reason = reason;
        this.changedBy = changedBy;
        this.createdAt = now;
    }

    /** Null for the first state. */
    public OrderStatus getFrom() {
        return from;
    }

    public OrderStatus getTo() {
        return to;
    }

    /** May be null. */
    public OrderStatusReason getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** An admin may be the customer too: some steps only an admin can take, whoever the order belongs to. */
    public OrderActor actor() {
        if (changedBy == null) {
            return OrderActor.SYSTEM;
        }
        if (reason == OrderStatusReason.ADMIN) {
            return OrderActor.ADMIN;
        }
        return switch (to) {
            case PREPARING, SHIPPED, DELIVERED, REFUNDED -> OrderActor.ADMIN;
            case PENDING_PAYMENT, PAID, CANCELLED, EXPIRED ->
                changedBy.equals(order.getUserId()) ? OrderActor.CUSTOMER : OrderActor.ADMIN;
        };
    }
}
