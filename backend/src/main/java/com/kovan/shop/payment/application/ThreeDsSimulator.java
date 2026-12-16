package com.kovan.shop.payment.application;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/** The bank's side of the 3D Secure step, if payments are only simulated ({@code app.payment.provider=mock}). */
public interface ThreeDsSimulator {

    /** The page of the simulated bank. */
    String PAGE_PATH = "/api/v1/payments/mock/3ds";

    /** @param cardLast4 the last four digits */
    record Challenge(String providerPaymentId, String orderNumber, BigDecimal amount, String cardLast4) {}

    /** What the bank asks the customer about; empty for an unknown payment. */
    Optional<Challenge> challenge(String providerPaymentId);

    /**
     * The customer has entered a code.
     *
     * @return the signed fields the bank's page posts to {@link #callbackUrl()}; empty for an unknown payment
     */
    Optional<Map<String, String>> answer(String providerPaymentId, String code);

    String callbackUrl();
}
