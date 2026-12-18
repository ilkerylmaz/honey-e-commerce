package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.catalog.CatalogImage;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.ordering.domain.OrderItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** A line of an order for admins: what the customer sees ({@link OrderItemResponse}) and the SKU. */
public record AdminOrderItemResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Refunds name their items by it")
        UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "As it was when the order was placed")
        String sku,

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
    static AdminOrderItemResponse of(OrderItem item, CatalogImage coverImage) {
        return new AdminOrderItemResponse(
                item.getId(),
                item.getSku(),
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
