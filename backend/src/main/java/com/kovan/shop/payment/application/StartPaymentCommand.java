package com.kovan.shop.payment.application;

import com.kovan.shop.payment.domain.CardDetails;
import java.util.UUID;

/** @param clientIp of the customer, for the provider */
public record StartPaymentCommand(
        UUID userId, String orderNumber, UUID idempotencyKey, CardDetails card, String clientIp) {}
