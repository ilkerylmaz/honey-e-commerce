package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.application.CartView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** A cart, corrected and priced from the current catalog (spec F3 §5). */
public record CartResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CartLineResponse> lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CartNoticeResponse> notices,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CartSummaryResponse summary) {

    public static CartResponse of(CartView cart) {
        return new CartResponse(
                cart.contents().lines().stream().map(CartLineResponse::of).toList(),
                cart.contents().notices().stream().map(CartNoticeResponse::of).toList(),
                CartSummaryResponse.of(cart));
    }
}
