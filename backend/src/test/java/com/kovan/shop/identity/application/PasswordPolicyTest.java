package com.kovan.shop.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Spec §6.2 password rules; the 72-byte limit counts UTF-8 bytes, so Turkish letters count double. */
class PasswordPolicyTest {

    private static final PasswordPolicy POLICY = PasswordPolicy.fromClasspath();

    @Test
    void acceptsAReasonablePassword() {
        assertThat(POLICY.check("Bal-Kovanı-2026!", "ayse@example.com")).isEmpty();
    }

    @Test
    void lengthIsCountedInCharactersNotBytes() {
        // 9 characters but 18 bytes: still too short.
        assertThat(POLICY.check("ğüşıöçĞÜŞ", null)).contains(PasswordPolicy.TOO_SHORT);
        assertThat(POLICY.check("ğüşıöçĞÜŞİ", null)).isEmpty();
    }

    @Test
    void atMost72Utf8Bytes() {
        String turkish72 = "ş".repeat(36);
        assertThat(turkish72.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        assertThat(POLICY.check(turkish72, null)).isEmpty();
        assertThat(POLICY.check(turkish72 + "a", null)).contains(PasswordPolicy.TOO_LONG);

        // 40 characters, 80 bytes: under any character limit, over the byte limit.
        assertThat(POLICY.check("çğ".repeat(20), null)).contains(PasswordPolicy.TOO_LONG);
        assertThat(POLICY.check("a".repeat(72), null)).isEmpty();
        assertThat(POLICY.check("a".repeat(73), null)).contains(PasswordPolicy.TOO_LONG);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "qwertyuiop",
                "QWERTYUIOP",
                "1234567890",
                "password123",
                "Galatasaray1905",
                "FENERBAHCE1907",
                "İstanbul1453",
                "ISTANBUL1453",
                "seniseviyorum",
                "ŞİFRE123456"
            })
    void rejectsCommonPasswordsInAnyCase(String password) {
        assertThat(POLICY.check(password, null)).contains(PasswordPolicy.TOO_COMMON);
    }

    @Test
    void rejectsTheEmailAddressItself() {
        assertThat(POLICY.check("Ayse.Yilmaz@Example.com", "ayse.yilmaz@example.com"))
                .contains(PasswordPolicy.TOO_COMMON);
        assertThat(POLICY.check("ayse.yilmaz@example.com!", "ayse.yilmaz@example.com"))
                .isEmpty();
    }

    @Test
    void lengthRulesComeBeforeTheList() {
        assertThat(POLICY.check("123456", null)).contains(PasswordPolicy.TOO_SHORT);
    }

    @Test
    void nullIsLeftToNotNull() {
        assertThat(POLICY.check(null, "a@b.c")).isEmpty();
    }

    @Test
    void listHasAboutAThousandEntries() {
        assertThat(POLICY.size()).isGreaterThan(1000);
        assertThat(new PasswordPolicy(List.of(" Kovan12345 ", "", "#")).check("KOVAN12345", null))
                .contains(PasswordPolicy.TOO_COMMON);
    }
}
