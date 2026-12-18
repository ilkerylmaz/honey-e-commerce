package com.kovan.shop.ordering;

/** Why a paid order is undone (spec F5 §5.3). Stored by name in refunds.purpose. */
public enum RefundPurpose {
    /** Before the parcel left: the order ends as CANCELLED. */
    CANCELLATION,
    /** After the parcel arrived: the order ends as REFUNDED. */
    RETURN
}
