package com.kovan.shop.payment.domain;

/** Who handles a payment. Stored by name; also the values of {@code app.payment.provider}. */
public enum PaymentProvider {
    IYZICO,
    /** Charges nobody (local, test). */
    MOCK
}
