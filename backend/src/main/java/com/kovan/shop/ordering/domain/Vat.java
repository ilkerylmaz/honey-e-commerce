package com.kovan.shop.ordering.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Prices include VAT (spec F4 §5.2). */
public final class Vat {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Vat() {}

    /** The VAT inside {@code amount}, rounded half up to 2 decimals. */
    public static BigDecimal includedIn(BigDecimal amount, int ratePercent) {
        BigDecimal rate = BigDecimal.valueOf(ratePercent);
        return amount.multiply(rate).divide(HUNDRED.add(rate), 2, RoundingMode.HALF_UP);
    }
}
