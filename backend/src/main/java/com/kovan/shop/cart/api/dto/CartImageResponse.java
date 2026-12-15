package com.kovan.shop.cart.api.dto;

import com.kovan.shop.catalog.CatalogImage;
import io.swagger.v3.oas.annotations.media.Schema;

/** The cover image of a product in the cart or among the favorites. */
public record CartImageResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Absolute URL or a path from the site root")
        String url,

        String altText) {

    /** @param image may be null */
    static CartImageResponse of(CatalogImage image) {
        return image == null ? null : new CartImageResponse(image.url(), image.altText());
    }
}
