package com.kovan.shop.payment.domain;

/** What the provider said about one item of a refund. Stored by name in refund_items.status. */
public enum RefundItemStatus {
    /** Never asked for. */
    PENDING,
    /** Asked for, and nobody knows whether the money went back. */
    UNCLEAR,
    SUCCEEDED,
    /** Clearly refused, and never unclear before. */
    FAILED
}
