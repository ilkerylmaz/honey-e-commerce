package com.kovan.shop.ordering.domain;

/** Why a payment attempt failed, as far as the customer may know it (spec F4 §7.2). Stored by name. */
public enum PaymentFailure {
    THREEDS_FAILED,
    INSUFFICIENT_FUNDS,
    CARD_EXPIRED,
    CVC_INVALID,
    CARD_NOT_PERMITTED,
    /** Everything else. A lost or stolen card or suspected fraud is not told. */
    CARD_DECLINED
}
