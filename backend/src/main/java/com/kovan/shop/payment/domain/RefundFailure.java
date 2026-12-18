package com.kovan.shop.payment.domain;

/** Why no money went back (spec F5 §5.3). Stored by name in refunds.failure_code. */
public enum RefundFailure {
    /** The bank has to close the day of the payment first. */
    TRY_TOMORROW,
    /** The bank does not refund this kind of card. */
    NOT_REFUNDABLE,
    /** Any other clear refusal. */
    REFUSED,
    /** An admin looked it up at the provider. */
    MARKED_NOT_REFUNDED
}
