package com.kovan.shop.ordering.domain;

/** Why an unpaid order was closed (spec F4 §6). Stored by name in order_status_history.reason. */
public enum OrderStatusReason {
    RESERVATION_EXPIRED,
    /** The customer gave the order up. */
    CUSTOMER,
    /** The customer checked out again. */
    REPLACED,
    ACCOUNT_DELETED
}
