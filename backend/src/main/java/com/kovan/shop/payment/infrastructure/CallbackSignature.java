package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.application.ThreeDsCallback;

/** iyzico's signature of a 3D Secure callback (spec F4 §8.1). */
final class CallbackSignature {

    private CallbackSignature() {}

    static String of(ThreeDsCallback callback, String secretKey) {
        return HmacSha256.ofFields(
                secretKey,
                callback.conversationData(),
                callback.conversationId(),
                callback.mdStatus(),
                callback.providerPaymentId(),
                callback.status());
    }

    static boolean isValid(ThreeDsCallback callback, String secretKey) {
        return HmacSha256.matches(of(callback, secretKey), callback.signature());
    }
}
