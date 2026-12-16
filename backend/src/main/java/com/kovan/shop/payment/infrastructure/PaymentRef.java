package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentProvider;
import java.time.Instant;
import java.util.UUID;

/**
 * Enough of a payment to lock it or to ask the provider about it.
 *
 * @param providerPaymentId null until the 3D Secure step is prepared
 * @param authorizingAt null until the card is to be charged
 */
public record PaymentRef(
        UUID id,
        UUID orderId,
        PaymentProvider provider,
        String conversationId,
        String providerPaymentId,
        Instant authorizingAt) {

    public String orderNumber() {
        return Payment.orderNumber(conversationId);
    }
}
