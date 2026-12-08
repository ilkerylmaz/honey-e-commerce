package com.kovan.shop.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OpaqueTokenTest {

    @Test
    void tokensAre256BitBase64UrlWithoutPadding() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String token = OpaqueToken.generate();
            assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
            assertThat(OpaqueToken.isWellFormed(token)).isTrue();
            tokens.add(token);
        }
        assertThat(tokens).hasSize(1000);
    }

    @Test
    void hashIsLowerCaseHexSha256AsTheDatabaseRequires() {
        // FIPS 180-2 test vector.
        assertThat(OpaqueToken.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(OpaqueToken.hash(OpaqueToken.generate())).matches("^[0-9a-f]{64}$");
    }

    @Test
    void malformedTokensAreRecognised() {
        assertThat(OpaqueToken.isWellFormed(null)).isFalse();
        assertThat(OpaqueToken.isWellFormed("")).isFalse();
        assertThat(OpaqueToken.isWellFormed("a".repeat(42))).isFalse();
        assertThat(OpaqueToken.isWellFormed("a".repeat(44))).isFalse();
        assertThat(OpaqueToken.isWellFormed("a".repeat(42) + "=")).isFalse();
        assertThat(OpaqueToken.isWellFormed("a".repeat(42) + "+")).isFalse();
    }
}
