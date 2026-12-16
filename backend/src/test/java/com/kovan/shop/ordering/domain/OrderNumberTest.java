package com.kovan.shop.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class OrderNumberTest {

    @Test
    void takesTheYearFromIstanbulTime() {
        assertThat(OrderNumber.of(Instant.parse("2026-12-31T20:59:59Z"), 123)).isEqualTo("KV-2026-000123");
        assertThat(OrderNumber.of(Instant.parse("2026-12-31T21:00:00Z"), 124)).isEqualTo("KV-2027-000124");
    }

    @Test
    void growsBeyondSixDigits() {
        assertThat(OrderNumber.of(Instant.parse("2026-06-01T00:00:00Z"), 1_234_567))
                .isEqualTo("KV-2026-1234567");
    }

    /** Some locales have digits of their own. */
    @Test
    void doesNotDependOnTheLocaleOfTheServer() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertThat(OrderNumber.of(Instant.parse("2026-06-01T00:00:00Z"), 1)).isEqualTo("KV-2026-000001");
        } finally {
            Locale.setDefault(before);
        }
    }
}
