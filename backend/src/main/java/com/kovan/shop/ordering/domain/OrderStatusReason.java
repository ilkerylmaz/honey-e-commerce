package com.kovan.shop.ordering.domain;

/** Why an order was closed (spec F4 §6, F5 §6). Stored by name in order_status_history.reason. */
public enum OrderStatusReason {
    RESERVATION_EXPIRED,
    /** The customer gave the order up. */
    CUSTOMER,
    /** The customer checked out again. */
    REPLACED,
    ACCOUNT_DELETED,
    /** An admin banned the customer before the order was paid. */
    ACCOUNT_BANNED,
    /** An admin cancelled or took back a paid order, and its money went back. */
    ADMIN
}
