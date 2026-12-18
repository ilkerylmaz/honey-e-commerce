package com.kovan.shop.payment.api.dto;

import com.kovan.shop.ordering.RefundPurpose;
import com.kovan.shop.payment.application.RefundView;
import com.kovan.shop.payment.domain.Refund;
import com.kovan.shop.payment.domain.RefundFailure;
import com.kovan.shop.payment.domain.RefundMethod;
import com.kovan.shop.payment.domain.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** One attempt to give the money of an order back. */
public record RefundResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "1, 2, ... within the order")
        int refundNo,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RefundPurpose purpose,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "CANCEL undoes the whole payment at once, REFUND goes item by item")
        RefundMethod method,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "PENDING: the result is open; try again or say how it ended, but not within a minute of"
                        + " lastRequestAt")
        RefundStatus status,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean restock,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
        @Schema(description = "Only if it failed") RefundFailure failureCode,

        @Schema(description = "The provider's own code for its last request")
        String providerErrorCode,

        @Schema(description = "The provider's reference; a REFUND has one per item")
        String providerRef,

        @Schema(description = "E-mail of the admin; absent if the account was deleted")
        String createdBy,

        @Schema(description = "E-mail of the admin who said how it ended")
        String resolvedBy,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastRequestAt,
        @Schema(description = "Only once it has ended") Instant completedAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Empty with method CANCEL")
        List<RefundItemResponse> items) {

    public static RefundResponse of(RefundView view) {
        Refund refund = view.refund();
        return new RefundResponse(
                refund.getRefundNo(),
                refund.getPurpose(),
                refund.getMethod(),
                refund.getAmount(),
                refund.getStatus(),
                refund.isRestock(),
                refund.getReason(),
                refund.getFailure(),
                refund.getProviderErrorCode(),
                refund.getProviderRef(),
                view.createdBy(),
                view.resolvedBy(),
                refund.getCreatedAt(),
                refund.getLastRequestAt(),
                refund.getCompletedAt(),
                refund.getItems().stream().map(RefundItemResponse::of).toList());
    }

    /** The reason may name people. */
    @Override
    public String toString() {
        return "RefundResponse[refundNo=" + refundNo + ", status=" + status + "]";
    }
}
