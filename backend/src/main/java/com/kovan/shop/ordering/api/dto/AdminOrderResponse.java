package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.application.AdminOrderView;
import com.kovan.shop.ordering.domain.Order;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An order for admins: what the customer sees ({@link OrderResponse}), who that is, and what happened when. */
public record AdminOrderResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "The order in the audit log")
        UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "KV-2026-000123")
        String number,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant placedAt,
        @Schema(description = "Only if paid") Instant paidAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "An unpaid order can be paid until then")
        Instant reservedUntil,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<AdminOrderItemResponse> items,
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

        @Schema(description = "Only once its money went back")
        Instant refundedAt,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "The result of a refund is open: the order can not be moved on")
        boolean refundOpen,

        @Schema(description = "Absent if the account was deleted")
        AdminOrderCustomerResponse customer,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Oldest first")
        List<OrderHistoryResponse> history,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LegalAcceptanceResponse> legalAcceptances) {

    public static AdminOrderResponse of(AdminOrderView view) {
        Order order = view.order().order();
        return new AdminOrderResponse(
                order.getId(),
                order.getNumber(),
                order.getStatus(),
                order.getPlacedAt(),
                order.getPaidAt(),
                order.getReservedUntil(),
                order.getItems().stream()
                        .map(item -> AdminOrderItemResponse.of(
                                item, view.order().coverImages().get(item.getVariantId())))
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
                order.getRefundedAt(),
                order.isRefundOpen(),
                AdminOrderCustomerResponse.of(view.customer()),
                view.history().stream().map(OrderHistoryResponse::of).toList(),
                view.legalAcceptances().stream()
                        .map(LegalAcceptanceResponse::of)
                        .toList());
    }

    @Override
    public String toString() {
        return "AdminOrderResponse[number=" + number + "]";
    }
}
