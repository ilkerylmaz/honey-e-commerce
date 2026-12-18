package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.Order;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** The parcel of an order. Carrier and tracking number are free text, not links. */
public record OrderShipmentResponse(
        @Schema(description = "If known") String carrier,
        @Schema(description = "If known") String trackingNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant shippedAt) {

    /** Null until the order is shipped. */
    static OrderShipmentResponse of(Order order) {
        return order.getShippedAt() == null
                ? null
                : new OrderShipmentResponse(
                        order.getShipment().carrier(), order.getShipment().trackingNumber(), order.getShippedAt());
    }
}
