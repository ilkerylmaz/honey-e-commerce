package com.kovan.shop.payment.domain;

/**
 * The card a customer pays with, on its way to the payment provider. Never stored or logged (spec F4 §4.2, §8.2); only
 * {@link #last4()} is kept.
 *
 * @param number digits only
 * @param expireMonth two digits
 * @param expireYear four digits
 */
public record CardDetails(
        String holderName,
        SensitiveText number,
        SensitiveText expireMonth,
        SensitiveText expireYear,
        SensitiveText cvc) {

    public String last4() {
        String digits = number.reveal();
        return digits.substring(digits.length() - 4);
    }

    @Override
    public String toString() {
        return "CardDetails[omitted]";
    }
}
