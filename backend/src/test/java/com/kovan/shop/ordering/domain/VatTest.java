package com.kovan.shop.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec F4 acceptance criterion 19: the VAT inside a price, to the kuruş. */
class VatTest {

    @ParameterizedTest
    @CsvSource({
        "101.00, 1, 1.00",
        "110.00, 10, 10.00",
        "120.00, 20, 20.00",
        "349.90, 1, 3.46", // 3.4643...
        "49.00, 20, 8.17", // 8.1666...
        "0.03, 20, 0.01", // exactly 0.005: half up
        "0.02, 20, 0.00", // 0.0033...
        "99.99, 0, 0.00",
        "0.00, 20, 0.00",
        "9999999.99, 20, 1666666.67"
    })
    void isRoundedHalfUpToTwoDecimals(String amount, int rate, String vat) {
        assertThat(Vat.includedIn(new BigDecimal(amount), rate)).isEqualTo(new BigDecimal(vat));
    }
}
