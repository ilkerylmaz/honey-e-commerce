package com.kovan.shop.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CardRulesTest {

    /** 13, 15, 16 and 19 digits. */
    @ParameterizedTest
    @ValueSource(strings = {"4222222222222", "374427000000003", "5528790000000008", "4000000000000000006"})
    void validNumbers(String number) {
        assertThat(CardRules.isNumber(number)).isTrue();
    }

    /** Wrong check digit, swapped digits, 12 and 20 digits, other characters and other digits than ASCII. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "5528790000000009",
                "5527890000000008",
                "422222222222",
                "40000000000000000002",
                "5528 7900 0000 0008",
                "552879000000000a",
                "٥٥٢٨٧٩٠٠٠٠٠٠٠٠٠٨"
            })
    void invalidNumbers(String number) {
        assertThat(CardRules.isNumber(number)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
        "123, 5528790000000008, true",
        "1234, 5528790000000008, false",
        "12, 5528790000000008, false",
        "12a, 5528790000000008, false",
        "1234, 374427000000003, true",
        "123, 374427000000003, false",
        "123, '', true"
    })
    void cvc(String cvc, String number, boolean valid) {
        assertThat(CardRules.isCvc(cvc, number)).isEqualTo(valid);
    }

    @Test
    void monthsAndYears() {
        assertThat(new String[] {"1", "01", "9", "10", "12"}).allMatch(CardRules::isMonth);
        assertThat(new String[] {"", "0", "00", "13", "001", "-1", "x"}).noneMatch(CardRules::isMonth);
        assertThat(CardRules.isYear("2030")).isTrue();
        assertThat(new String[] {"", "30", "20300", "x"}).noneMatch(CardRules::isYear);
    }

    /** Until the end of the month where the shop is: 21:00 UTC is midnight in Istanbul. */
    @ParameterizedTest
    @CsvSource({
        "12, 2026, 2026-12-31T20:59:59Z, false",
        "12, 2026, 2026-12-31T21:00:00Z, true",
        "1, 2027, 2026-12-31T21:00:00Z, false",
        "11, 2026, 2026-12-01T10:00:00Z, true"
    })
    void expiry(String month, String year, Instant now, boolean expired) {
        assertThat(CardRules.isExpired(month, year, now)).isEqualTo(expired);
    }

    @Test
    void anImpossibleDateIsNotRepeatedInTheError() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CardRules.isExpired("13", "2030", Instant.EPOCH))
                .withMessageNotContaining("13")
                .withNoCause();
    }
}
