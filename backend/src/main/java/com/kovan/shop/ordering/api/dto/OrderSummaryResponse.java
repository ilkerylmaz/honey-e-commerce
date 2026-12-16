package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.OrderStatus;
import com.kovan.shop.ordering.domain.OrderSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** An order in the list. */
public record OrderSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant placedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal grandTotal,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Sum of the quantities")
        int itemCount) {

    public static OrderSummaryResponse of(OrderSummary order) {
        return new OrderSummaryResponse(
                order.number(),
                order.placedAt(),
                order.status(),
                order.grandTotal(),
                Math.toIntExact(order.itemCount()));
    }
}
