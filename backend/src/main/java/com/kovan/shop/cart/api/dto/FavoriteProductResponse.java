package com.kovan.shop.cart.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.ProductCard;
import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * A favorite product, field by field the same JSON as a product of {@code GET /products}, so that the frontend shows
 * both with one card. A module cannot use another one's response types (ADR-0010), hence the copy; FavoriteTest
 * compares the two.
 */
public record FavoriteProductResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String shortDescription,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ProductType productType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FavoriteCategoryResponse category,
        CartImageResponse coverImage,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Price of the cheapest active variant")
        BigDecimal priceFrom,

        @Schema(description = "compareAtPrice of that same variant, if it has one")
        BigDecimal compareAtPriceFrom,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasMultipleVariants,

        @Schema(description = "The active variant if there is exactly one")
        UUID singleVariantId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "IN_STOCK or OUT_OF_STOCK")
        StockStatus stockStatus,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @JsonProperty("isFeatured")
        boolean isFeatured) {

    public static FavoriteProductResponse of(ProductCard card) {
        return new FavoriteProductResponse(
                card.id(),
                card.slug(),
                card.name(),
                card.shortDescription(),
                card.productType(),
                new FavoriteCategoryResponse(card.categorySlug(), card.categoryName()),
                CartImageResponse.of(card.coverImage()),
                card.priceFrom(),
                card.compareAtPriceFrom(),
                card.hasMultipleVariants(),
                card.singleVariantId(),
                card.stockStatus(),
                card.featured());
    }
}
