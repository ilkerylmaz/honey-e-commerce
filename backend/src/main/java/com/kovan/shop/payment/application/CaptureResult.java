package com.kovan.shop.payment.application;

import com.kovan.shop.ordering.PaymentFailure;
import java.math.BigDecimal;
import java.util.List;

/** What the provider says about charging a card (spec F4 §5.5). */
public sealed interface CaptureResult {

    /**
     * Charged, and the answer's signature is right. The caller still has to compare everything else with the payment.
     *
     * @param association e.g. MASTER_CARD; may be null, like {@code family}
     */
    record Captured(
            String providerPaymentId,
            String conversationId,
            String basketId,
            BigDecimal price,
            BigDecimal paidPrice,
            String currency,
            String association,
            String family,
            List<Item> items)
            implements CaptureResult {

        /** @param itemId the basket item's id, see {@link PaymentGateway#SHIPPING_ITEM} */
        public record Item(String itemId, String transactionId, BigDecimal paidPrice) {}
    }

    /** Surely not charged. @param providerErrorCode may be null */
    record Declined(PaymentFailure failure, String providerErrorCode) implements CaptureResult {}

    /** The provider still waits for the order to charge the card: it was not charged, unless that is on its way. */
    record NotRequested() implements CaptureResult {}

    /**
     * Nobody knows yet: no or no usable answer, or the provider is still looking at it.
     *
     * @param reason for the log: no card data, no text of the provider
     */
    record Open(String reason) implements CaptureResult {}

    /** The answer's signature is wrong, so it says nothing. */
    record Untrusted() implements CaptureResult {}
}
