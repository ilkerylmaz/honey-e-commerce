package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.domain.PaymentFailure;
import com.kovan.shop.ordering.domain.PaymentState;
import io.swagger.v3.oas.annotations.media.Schema;

/** The payment of an order (spec F4 §5). */
public record OrderPaymentResponse(
        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "AWAITING: can be paid. PROCESSING: the result is open. CLOSED: closed without a payment")
        PaymentState state,

        @Schema(description = "Why the last attempt failed; absent if none did")
        PaymentFailure lastFailure,

        @Schema(description = "Only if paid") String cardLast4,
        @Schema(description = "Only if paid") String cardAssociation) {

    static OrderPaymentResponse of(Order order) {
        return new OrderPaymentResponse(
                order.paymentState(),
                order.getLastPaymentFailure(),
                order.getPaidCardLast4(),
                order.getPaidCardAssociation());
    }
}
