package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.ordering.PaymentFailure;
import java.util.Arrays;
import java.util.Optional;

/** The cards the simulation knows: numbers of iyzico's sandbox, which belong to nobody (spec F4 §8.1). */
enum MockCard {
    MASTERCARD("5528790000000008", "MASTER_CARD", null, null),
    AMEX("374427000000003", "AMERICAN_EXPRESS", null, null),
    INSUFFICIENT_FUNDS("4111111111111129", "VISA", PaymentFailure.INSUFFICIENT_FUNDS, "10051"),
    DECLINED("4129111111111111", "VISA", PaymentFailure.CARD_DECLINED, "10005"),
    EXPIRED("4125111111111115", "VISA", PaymentFailure.CARD_EXPIRED, "10054"),
    WRONG_CVC("4124111111111116", "VISA", PaymentFailure.CVC_INVALID, "10084"),
    NOT_PERMITTED("4123111111111117", "VISA", PaymentFailure.CARD_NOT_PERMITTED, "10057"),
    /** Can be charged, but the bank does not give the money back. */
    NEVER_REFUNDED("5406670000000009", "MASTER_CARD", null, null),
    /** The bank does not recognise the customer, whatever the code. */
    THREEDS_FAILS("4131111111111117", "VISA", null, null);

    private final String number;
    private final String association;
    private final PaymentFailure failure;
    private final String errorCode;

    MockCard(String number, String association, PaymentFailure failure, String errorCode) {
        this.number = number;
        this.association = association;
        this.failure = failure;
        this.errorCode = errorCode;
    }

    static Optional<MockCard> of(String number) {
        return Arrays.stream(values())
                .filter(card -> card.number.equals(number))
                .findFirst();
    }

    String association() {
        return association;
    }

    /** Null if the card can be charged. */
    PaymentFailure failure() {
        return failure;
    }

    /** As iyzico names the failure; null without one. */
    String errorCode() {
        return errorCode;
    }
}
