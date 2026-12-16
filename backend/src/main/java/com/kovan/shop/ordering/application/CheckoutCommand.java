package com.kovan.shop.ordering.application;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * An order the customer confirmed, with both legal texts accepted.
 *
 * @param idempotencyKey new for every order the customer wants; the same one only to repeat a request
 * @param billingAddressId the shipping address again if the customer chose no other
 * @param customerNote may be null
 * @param expectedTotal the total the customer saw and agreed to
 * @param ip where the request came from, kept with the accepted texts
 */
public record CheckoutCommand(
        UUID userId,
        UUID idempotencyKey,
        UUID shippingAddressId,
        UUID billingAddressId,
        String customerNote,
        BigDecimal expectedTotal,
        InetAddress ip) {

    public CheckoutCommand {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(shippingAddressId, "shippingAddressId");
        billingAddressId = billingAddressId == null ? shippingAddressId : billingAddressId;
        Objects.requireNonNull(expectedTotal, "expectedTotal");
        Objects.requireNonNull(ip, "ip");
    }

    /**
     * SHA-256 of what the customer asked for, to tell a repeated request from another one with the same key. Not of the
     * IP: a phone may change networks between the two. The note comes last because only it has a free form.
     */
    String requestHash() {
        String request = String.join(
                "\n",
                shippingAddressId.toString(),
                billingAddressId.toString(),
                expectedTotal.stripTrailingZeros().toPlainString(),
                customerNote == null ? "" : customerNote);
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(request.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "CheckoutCommand[userId=" + userId + ", idempotencyKey=" + idempotencyKey + "]";
    }
}
