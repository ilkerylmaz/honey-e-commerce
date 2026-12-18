package com.kovan.shop.payment.api.dto;

import com.kovan.shop.payment.domain.RefundItem;
import com.kovan.shop.payment.domain.RefundItemStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** One charged item of a refund. */
public record RefundItemResponse(
        @Schema(description = "The id of the order's item; absent for shipping")
        UUID orderItemId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "What the provider said. UNCLEAR: nobody knows whether the money went back")
        RefundItemStatus status,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "The provider's number of the item")
        String providerTransactionId,

        String providerRef,
        String providerErrorCode) {

    static RefundItemResponse of(RefundItem item) {
        return new RefundItemResponse(
                item.getOrderItemId(),
                item.getAmount(),
                item.getStatus(),
                item.getProviderTransactionId(),
                item.getProviderRef(),
                item.getProviderErrorCode());
    }
}
