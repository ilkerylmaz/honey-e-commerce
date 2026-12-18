package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.application.OrderView;
import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** An order with everything the customer may know about it. */
public record OrderResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "KV-2026-000123")
        String number,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant placedAt,
        @Schema(description = "Only if paid") Instant paidAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "An unpaid order can be paid until then")
        Instant reservedUntil,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OrderItemResponse> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal subtotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal shippingFee,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "The VAT inside grandTotal")
        BigDecimal taxTotal,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal grandTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderAddressResponse shippingAddress,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderAddressResponse billingAddress,
        String customerNote,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderPaymentResponse payment,
        @Schema(description = "Only once shipped") OrderShipmentResponse shipment,
        @Schema(description = "Only once delivered") Instant deliveredAt,

        @Schema(description = "Only once the money of a paid order went back")
        Instant refundedAt) {

    public static OrderResponse of(OrderView view) {
        Order order = view.order();
        return new OrderResponse(
                order.getNumber(),
                order.getStatus(),
                order.getPlacedAt(),
                order.getPaidAt(),
                order.getReservedUntil(),
                order.getItems().stream()
                        .map(item ->
                                OrderItemResponse.of(item, view.coverImages().get(item.getVariantId())))
                        .toList(),
                order.getSubtotal(),
                order.getShippingFee(),
                order.getTaxTotal(),
                order.getGrandTotal(),
                OrderAddressResponse.of(order.getShippingAddress()),
                OrderAddressResponse.of(order.getBillingAddress()),
                order.getCustomerNote(),
                OrderPaymentResponse.of(order),
                OrderShipmentResponse.of(order),
                order.getDeliveredAt(),
                order.getRefundedAt());
    }

    @Override
    public String toString() {
        return "OrderResponse[number=" + number + "]";
    }
}
