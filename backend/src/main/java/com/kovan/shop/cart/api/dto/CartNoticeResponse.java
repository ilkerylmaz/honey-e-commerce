package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.domain.CartNotice;
import com.kovan.shop.cart.domain.CartNoticeCode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Something the customer should know about the cart (spec F3 §5). Not an error. */
public record CartNoticeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CartNoticeCode code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID variantId,

        @Schema(description = "Missing if the variant is unknown")
        String productName,

        @Schema(description = "The new quantity, only with QUANTITY_REDUCED")
        Integer quantity) {

    static CartNoticeResponse of(CartNotice notice) {
        return new CartNoticeResponse(notice.code(), notice.variantId(), notice.productName(), notice.quantity());
    }
}
