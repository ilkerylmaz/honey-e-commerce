package com.kovan.shop.catalog.api.dto;

import com.kovan.shop.catalog.application.ImageView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A product image in the storefront. {@code sortOrder} 0 is the cover. The admin API has its own AdminImageResponse. */
public record ImageResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Absolute URL or a path from the site root (spec §6.1)")
        String url,

        String altText,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sortOrder) {

    public static ImageResponse of(ImageView image) {
        return new ImageResponse(image.id(), image.url(), image.altText(), image.sortOrder());
    }
}
