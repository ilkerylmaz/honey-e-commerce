package com.kovan.shop.ordering.domain;

/** Where the payment of an order stands, for the customer (spec F4 §5). */
public enum PaymentState {
    /** Can be paid; nothing was charged. */
    AWAITING,
    /** The result of a payment is open. */
    PROCESSING,
    PAID,
    /** Closed without a payment. */
    CLOSED
}
