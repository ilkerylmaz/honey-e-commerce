package com.kovan.shop.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One request to the provider, recorded with the refund before it is sent.
 *
 * @param itemId null to cancel the whole payment
 * @param providerTransactionId of the item; null like {@code itemId}
 * @param repeated whether an earlier request for the same money was left unclear. A refusal says nothing then: it may
 *     come from the success of that one
 * @param requestedAt tells the request from a later one
 */
public record RefundCall(
        UUID itemId, String providerTransactionId, BigDecimal amount, boolean repeated, Instant requestedAt) {}
