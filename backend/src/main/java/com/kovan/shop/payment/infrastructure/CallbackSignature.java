package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.application.ThreeDsCallback;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * iyzico's signature of a 3D Secure callback (spec F4 §8.1): HMAC-SHA256 in hex over the fields, joined by colons. A
 * missing field counts as an empty one.
 */
final class CallbackSignature {

    private static final String ALGORITHM = "HmacSHA256";

    private CallbackSignature() {}

    static String of(ThreeDsCallback callback, String secretKey) {
        return sign(
                secretKey,
                callback.conversationData(),
                callback.conversationId(),
                callback.mdStatus(),
                callback.providerPaymentId(),
                callback.status());
    }

    /** In constant time, so that the answer's timing says nothing about the right signature. */
    static boolean isValid(ThreeDsCallback callback, String secretKey) {
        return callback.signature() != null
                && MessageDigest.isEqual(
                        of(callback, secretKey).getBytes(StandardCharsets.UTF_8),
                        callback.signature().getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(String secretKey, String... fields) {
        String text =
                Arrays.stream(fields).map(field -> field == null ? "" : field).collect(Collectors.joining(":"));
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
