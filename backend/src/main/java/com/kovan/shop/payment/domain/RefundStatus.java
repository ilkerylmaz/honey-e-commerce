package com.kovan.shop.payment.domain;

/** Stored by name in refunds.status. */
public enum RefundStatus {
    /** The provider is being asked, or nobody knows yet how it ended. */
    PENDING,
    /** All the money went back. */
    SUCCEEDED,
    /** No money went back. */
    FAILED
}
