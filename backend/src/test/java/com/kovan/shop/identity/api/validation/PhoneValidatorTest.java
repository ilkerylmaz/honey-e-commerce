package com.kovan.shop.identity.api.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Spec §6.2 "phone": a Turkish number is stored as {@code +90} and 10 digits. The conversion from {@code 05xx...} is the
 * frontend's job (shared/lib/phone.test.ts); the backend only accepts the stored form and refuses everything else.
 */
class PhoneValidatorTest {

    private final PhoneValidator validator = new PhoneValidator();

    @Test
    void emptyIsLeftToTheOtherConstraints() {
        // null: field not sent; "": clears the phone on PATCH /me (NotBlank rejects it on addresses).
        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid("", null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+905321234567", "+902125550011", "+900000000000"})
    void acceptsPlusNinetyAndTenDigits(String phone) {
        assertThat(validator.isValid(phone, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "05321234567", // national form: the frontend converts it
                "5321234567",
                "905321234567",
                "+90532123456", // 9 digits
                "+9053212345678", // 11 digits
                "+90 532 123 45 67",
                "+905321234567 ", // no trimming here
                " +905321234567",
                "+905321234567\n", // $ would let a trailing line break through; the pattern must not
                "+90532123456١", // Arabic-Indic digit: not an ASCII digit
                "+90532123456\u0000",
                "+90532123456‮",
                "+15551234567",
                "+90abcdefghij",
                " "
            })
    void refusesEverythingElse(String phone) {
        assertThat(validator.isValid(phone, null)).isFalse();
    }
}
