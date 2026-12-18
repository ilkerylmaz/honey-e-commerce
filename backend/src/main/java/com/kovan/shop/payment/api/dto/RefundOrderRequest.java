package com.kovan.shop.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /admin/orders/{number}/refund (spec F5 §5.3). The reason is trimmed before validation. */
public record RefundOrderRequest(
        @Schema(description = "One line of text, for the admins only")
        @NotNull
        @Size(min = CancelOrderRequest.MIN_REASON, max = CancelOrderRequest.MAX_REASON)
        @Pattern(regexp = CancelOrderRequest.PLAIN_TEXT, message = CancelOrderRequest.REASON_INVALID_CHARACTERS)
        String reason,

        @Schema(description = "Whether the pieces can be sold again: puts them back into stock") @NotNull
        Boolean restock) {

    public RefundOrderRequest {
        reason = reason == null ? null : reason.strip();
    }

    /** The reason may name people. */
    @Override
    public String toString() {
        return "RefundOrderRequest[restock=" + restock + ", reason omitted]";
    }
}
