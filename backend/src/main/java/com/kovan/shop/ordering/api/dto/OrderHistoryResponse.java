package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.OrderActor;
import com.kovan.shop.ordering.domain.OrderStatus;
import com.kovan.shop.ordering.domain.OrderStatusChange;
import com.kovan.shop.ordering.domain.OrderStatusReason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** One step in the life of an order. */
public record OrderHistoryResponse(
        @Schema(description = "Absent for the first state") OrderStatus fromStatus,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus toStatus,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant changedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderActor changedBy,
        @Schema(description = "Why the order was closed") OrderStatusReason reason) {

    static OrderHistoryResponse of(OrderStatusChange change) {
        return new OrderHistoryResponse(
                change.getFrom(), change.getTo(), change.getCreatedAt(), change.actor(), change.getReason());
    }
}
