package com.kovan.shop.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The way to the bank (spec F4 §5). */
public record StartPaymentResponse(
        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description =
                        "An HTML document that has to replace the current page. It takes the customer to the bank")
        String threeDsHtml) {

    /** It carries a one-time way into the bank's page. */
    @Override
    public String toString() {
        return "StartPaymentResponse[omitted]";
    }
}
