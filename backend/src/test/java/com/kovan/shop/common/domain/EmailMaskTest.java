package com.kovan.shop.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EmailMaskTest {

    @ParameterizedTest
    @CsvSource(
            nullValues = "NULL",
            value = {
                "ayse@ornek.com, a***@ornek.com",
                "a@ornek.com, a***@ornek.com",
                "  Ayse.Yilmaz@Ornek.com , A***@Ornek.com",
                "şule@örnek.com.tr, ş***@örnek.com.tr",
                "no-at-sign, ***",
                "@ornek.com, ***",
                "ayse@, ***",
                "NULL, ***"
            })
    void keepsFirstCharacterAndDomainOnly(String email, String masked) {
        assertThat(EmailMask.mask(email)).isEqualTo(masked);
    }
}
