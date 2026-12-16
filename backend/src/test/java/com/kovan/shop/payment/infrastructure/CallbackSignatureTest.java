package com.kovan.shop.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.application.ThreeDsCallback;
import org.junit.jupiter.api.Test;

class CallbackSignatureTest {

    private static final String KEY = "secret";

    private static ThreeDsCallback callback(String signature) {
        return new ThreeDsCallback("success", "77", "data", "KV-2026-000001-1", "1", signature);
    }

    /** printf 'data:KV-2026-000001-1:1:77:success' | openssl dgst -sha256 -hmac secret */
    @Test
    void isTheHmacOfTheFieldsInIyzicosOrder() {
        assertThat(CallbackSignature.of(callback(null), KEY))
                .isEqualTo("61f7ccb1c67dfab1054bf6caa5570d3be57c24d3058cc1b5a9c88347fc525e2c");
    }

    @Test
    void onlyTheRightOneIsValid() {
        String right = CallbackSignature.of(callback(null), KEY);

        assertThat(CallbackSignature.isValid(callback(right), KEY)).isTrue();
        assertThat(CallbackSignature.isValid(callback(right), "other")).isFalse();
        assertThat(CallbackSignature.isValid(callback(right.substring(1)), KEY)).isFalse();
        assertThat(CallbackSignature.isValid(callback(""), KEY)).isFalse();
        assertThat(CallbackSignature.isValid(callback(null), KEY)).isFalse();
    }

    @Test
    void aMissingFieldCountsAsAnEmptyOne() {
        assertThat(CallbackSignature.of(new ThreeDsCallback("failure", null, null, "x", "0", null), KEY))
                .isEqualTo(CallbackSignature.of(new ThreeDsCallback("failure", "", "", "x", "0", null), KEY));
    }
}
