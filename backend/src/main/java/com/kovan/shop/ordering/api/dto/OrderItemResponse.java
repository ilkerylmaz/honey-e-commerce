package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.catalog.CatalogImage;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.ordering.domain.OrderItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** A line of an order: the product as it was when the order was placed, with its current picture. */
public record OrderItemResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String productName,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "May lead nowhere by now")
        String productSlug,

        OrderImageResponse coverImage,

        @Schema(description = "At least one of weightGrams and volumeMl is set")
        Integer weightGrams,

        Integer volumeMl,
        Packaging packaging,
        String originRegion,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "VAT included")
        BigDecimal unitPrice,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int quantity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal lineTotal) {

    /** @param coverImage may be null */
    static OrderItemResponse of(OrderItem item, CatalogImage coverImage) {
        return new OrderItemResponse(
                item.getProductName(),
                item.getProductSlug(),
                OrderImageResponse.of(coverImage),
                item.getWeightGrams(),
                item.getVolumeMl(),
                item.getPackaging(),
                item.getOriginRegion(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getLineTotal());
    }
}
