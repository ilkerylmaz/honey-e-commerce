package com.kovan.shop.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Body of POST /admin/orders/{number}/refund/resolution (spec F5 §5.3). */
public record ResolveRefundRequest(
        @Schema(description = "All the money went back, or none did") @NotNull
        RefundOutcome outcome) {

    public enum RefundOutcome {
        REFUNDED,
        NOT_REFUNDED
    }
}
