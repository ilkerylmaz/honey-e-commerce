package com.kovan.shop.payment.domain;

import com.kovan.shop.common.domain.ShopTime;
import java.time.Instant;
import java.time.LocalDate;

/** How the provider is asked for the money (spec F5 §5.3). Stored by name in refunds.method. */
public enum RefundMethod {
    /** The whole payment, in one request. Banks only do it on the day of the payment. */
    CANCEL,
    /** Item by item. Banks may refuse it on the day of the payment. */
    REFUND;

    static RefundMethod of(Instant chargedAt, Instant now) {
        return day(chargedAt).equals(day(now)) ? CANCEL : REFUND;
    }

    private static LocalDate day(Instant instant) {
        return instant.atZone(ShopTime.ZONE).toLocalDate();
    }
}
