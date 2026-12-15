package com.kovan.shop.cart.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Amounts have two decimals, rounded half up (ADR-0006). */
final class Money {

    static final BigDecimal ZERO = round(BigDecimal.ZERO);

    private Money() {}

    static BigDecimal round(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
