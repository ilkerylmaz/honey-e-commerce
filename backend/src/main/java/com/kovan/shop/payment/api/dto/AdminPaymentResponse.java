package com.kovan.shop.payment.api.dto;

import com.kovan.shop.payment.domain.FailureCode;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** One attempt to pay an order. */
public record AdminPaymentResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "1, 2, ... within the order")
        int attemptNo,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentProvider provider,

        @Schema(description = "The provider's number of the payment, to find it there")
        String providerPaymentId,

        String cardLast4,
        @Schema(description = "Only if it succeeded") String cardAssociation,
        @Schema(description = "Only if it failed") FailureCode failureCode,
        @Schema(description = "The provider's own code") String providerErrorCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(description = "Only once it has ended") Instant completedAt) {

    static AdminPaymentResponse of(Payment payment) {
        return new AdminPaymentResponse(
                payment.getAttemptNo(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getProvider(),
                payment.getProviderPaymentId(),
                payment.getCardLast4(),
                payment.getCardAssociation(),
                payment.getFailureCode(),
                payment.getProviderErrorCode(),
                payment.getCreatedAt(),
                payment.getCompletedAt());
    }
}
