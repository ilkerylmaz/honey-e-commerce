package com.kovan.shop.cart.domain;

import com.kovan.shop.cart.ShippingQuote;
import java.math.BigDecimal;

/** A flat fee, free from a subtotal on (spec F3 §3 "Kargo", PLAN §8.4); without a fee nothing is missing to that. */
public record ShippingRule(BigDecimal flatFee, BigDecimal freeThreshold) {

    public ShippingRule {
        flatFee = Money.round(flatFee);
        freeThreshold = Money.round(freeThreshold);
        if (flatFee.signum() < 0 || freeThreshold.signum() < 0) {
            throw new IllegalArgumentException("shipping amounts must not be negative");
        }
    }

    public ShippingQuote quote(BigDecimal subtotal) {
        BigDecimal remaining = flatFee.signum() == 0
                ? Money.ZERO
                : Money.round(freeThreshold.subtract(subtotal)).max(Money.ZERO);
        boolean free = subtotal.signum() == 0 || remaining.signum() == 0;
        return new ShippingQuote(free ? Money.ZERO : flatFee, freeThreshold, remaining);
    }
}
