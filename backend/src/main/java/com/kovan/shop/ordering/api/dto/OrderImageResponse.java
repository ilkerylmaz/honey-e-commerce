package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.catalog.CatalogImage;
import io.swagger.v3.oas.annotations.media.Schema;

/** The cover image of an ordered product, as it is now. */
public record OrderImageResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Absolute URL or a path from the site root")
        String url,

        String altText) {

    /** @param image may be null */
    static OrderImageResponse of(CatalogImage image) {
        return image == null ? null : new OrderImageResponse(image.url(), image.altText());
    }
}
