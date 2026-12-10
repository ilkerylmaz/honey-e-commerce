package com.kovan.shop.catalog.api.admin.dto;

import com.kovan.shop.catalog.application.ImageView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A product image in the admin API. The same fields as the storefront's ImageResponse for now; a separate type so that
 * admin-only fields (storage details, upload time, ...) can be added without reaching the public API.
 */
public record AdminImageResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Absolute URL or a path from the site root (spec §6.1)")
        String url,

        String altText,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "0 is the cover")
        int sortOrder) {

    public static AdminImageResponse of(ImageView image) {
        return new AdminImageResponse(image.id(), image.url(), image.altText(), image.sortOrder());
    }
}
