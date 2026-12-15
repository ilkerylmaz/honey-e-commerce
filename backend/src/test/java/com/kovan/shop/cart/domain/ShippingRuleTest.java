package com.kovan.shop.cart.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.cart.ShippingQuote;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec F3 §5.1 rule 4, acceptance criterion 13. */
class ShippingRuleTest {

    private static final ShippingRule RULE = new ShippingRule(new BigDecimal("49"), new BigDecimal("750"));

    @ParameterizedTest(name = "subtotal {0} -> fee {1}, remaining {2}")
    @CsvSource({
        "0.00, 0.00, 750.00",
        "0.01, 49.00, 749.99",
        "749.99, 49.00, 0.01",
        "750.00, 0.00, 0.00",
        "1200.00, 0.00, 0.00"
    })
    void feeAndRemaining(BigDecimal subtotal, BigDecimal fee, BigDecimal remaining) {
        assertThat(RULE.quote(subtotal)).isEqualTo(new ShippingQuote(fee, new BigDecimal("750.00"), remaining));
    }

    @Test
    void negativeSettingsAreRefused() {
        assertThatThrownBy(() -> new ShippingRule(new BigDecimal("-1"), BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
