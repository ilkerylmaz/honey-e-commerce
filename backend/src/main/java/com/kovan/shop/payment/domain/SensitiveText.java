package com.kovan.shop.payment.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Objects;

/**
 * Text that must not be seen: a card number, an expiry date or a CVC (spec F4 §8.2). Whatever prints it, a log statement
 * of a library included, gets {@value #MASK}. Deliberately not a record and without a getter, so nothing can write it
 * as JSON or store it either; {@link #reveal()} is for checking it and for sending it to the payment provider.
 */
public final class SensitiveText {

    private static final String MASK = "***";

    private final String value;

    private SensitiveText(String value) {
        this.value = value;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static SensitiveText of(String value) {
        return new SensitiveText(Objects.requireNonNull(value));
    }

    public String reveal() {
        return value;
    }

    /** People group the digits of a card number. */
    public SensitiveText withoutSpaces() {
        return new SensitiveText(value.replaceAll("\\s", ""));
    }

    @Override
    public String toString() {
        return MASK;
    }
}
