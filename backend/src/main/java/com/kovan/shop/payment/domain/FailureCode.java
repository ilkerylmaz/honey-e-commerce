package com.kovan.shop.payment.domain;

import com.kovan.shop.ordering.PaymentFailure;

/** Why an attempt failed (spec F4 §7.2). Stored by name in payments.failure_code. */
public enum FailureCode {
    THREEDS_FAILED(PaymentFailure.THREEDS_FAILED),
    INSUFFICIENT_FUNDS(PaymentFailure.INSUFFICIENT_FUNDS),
    CARD_EXPIRED(PaymentFailure.CARD_EXPIRED),
    CVC_INVALID(PaymentFailure.CVC_INVALID),
    CARD_NOT_PERMITTED(PaymentFailure.CARD_NOT_PERMITTED),
    CARD_DECLINED(PaymentFailure.CARD_DECLINED),
    /** A newer attempt replaced it. */
    SUPERSEDED(null),
    /** The order could not be paid any more when the customer came back from the bank. Nothing was charged. */
    ORDER_EXPIRED(null),
    /** The provider could not be reached, or never heard of the charge. Nothing was charged. */
    PROVIDER_UNAVAILABLE(null);

    private final PaymentFailure shownToCustomer;

    FailureCode(PaymentFailure shownToCustomer) {
        this.shownToCustomer = shownToCustomer;
    }

    public static FailureCode of(PaymentFailure failure) {
        return valueOf(failure.name());
    }

    /** Null if the customer is told nothing. */
    public PaymentFailure shownToCustomer() {
        return shownToCustomer;
    }
}
