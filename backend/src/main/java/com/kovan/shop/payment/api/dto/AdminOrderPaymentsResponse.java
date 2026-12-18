package com.kovan.shop.payment.api.dto;

import com.kovan.shop.payment.application.OrderPaymentsView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Everything about the money of an order. Both lists oldest first. */
public record AdminOrderPaymentsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<AdminPaymentResponse> payments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RefundResponse> refunds) {

    public static AdminOrderPaymentsResponse of(OrderPaymentsView view) {
        return new AdminOrderPaymentsResponse(
                view.payments().stream().map(AdminPaymentResponse::of).toList(),
                view.refunds().stream().map(RefundResponse::of).toList());
    }
}
