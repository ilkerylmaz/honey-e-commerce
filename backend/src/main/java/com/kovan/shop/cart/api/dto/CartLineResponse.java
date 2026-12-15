package com.kovan.shop.cart.api.dto;

import com.kovan.shop.cart.domain.PricedLine;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.StockStatus;
import com.kovan.shop.catalog.VariantSnapshot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** A line of the cart with the current facts of its variant. No stock quantity (spec F3 §5). */
public record CartLineResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID variantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID productId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String productSlug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String productName,
        CartImageResponse coverImage,

        @Schema(description = "At least one of weightGrams and volumeMl is set")
        Integer weightGrams,

        Integer volumeMl,
        Packaging packaging,
        String originRegion,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Current price, VAT included")
        BigDecimal unitPrice,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int quantity,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "0.00 when out of stock")
        BigDecimal lineTotal,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StockStatus stockStatus) {

    static CartLineResponse of(PricedLine line) {
        VariantSnapshot variant = line.variant();
        return new CartLineResponse(
                variant.variantId(),
                variant.productId(),
                variant.productSlug(),
                variant.productName(),
                CartImageResponse.of(variant.coverImage()),
                variant.weightGrams(),
                variant.volumeMl(),
                variant.packaging(),
                variant.originRegion(),
                variant.price(),
                line.quantity(),
                line.lineTotal(),
                variant.stockStatus());
    }
}
