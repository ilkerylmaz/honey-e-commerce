package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.AdminOrderSummary;
import com.kovan.shop.ordering.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** An order in the admin's list. */
public record AdminOrderSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant placedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Of the shipping address")
        String recipientName,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Sum of the quantities")
        int itemCount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal grandTotal) {

    public static AdminOrderSummaryResponse of(AdminOrderSummary order) {
        return new AdminOrderSummaryResponse(
                order.number(),
                order.placedAt(),
                order.status(),
                order.recipientName(),
                order.itemCount(),
                order.grandTotal());
    }

    @Override
    public String toString() {
        return "AdminOrderSummaryResponse[number=" + number + "]";
    }
}
