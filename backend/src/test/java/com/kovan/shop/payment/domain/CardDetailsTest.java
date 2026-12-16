package com.kovan.shop.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CardDetailsTest {

    private final CardDetails card = new CardDetails(
            "Ada",
            SensitiveText.of("5528790000000008"),
            SensitiveText.of("12"),
            SensitiveText.of("2030"),
            SensitiveText.of("739"));

    @Test
    void nothingOfACardCanBePrinted() {
        assertThat(card.toString()).isEqualTo("CardDetails[omitted]");
        assertThat(card.number()).hasToString("***");
        assertThat("cvc=%s".formatted(card.cvc())).isEqualTo("cvc=***");
    }

    @Test
    void onlyTheLastFourDigitsAreKept() {
        assertThat(card.last4()).isEqualTo("0008");
        assertThat(SensitiveText.of(" 55 28\t").withoutSpaces().reveal()).isEqualTo("5528");
    }
}
