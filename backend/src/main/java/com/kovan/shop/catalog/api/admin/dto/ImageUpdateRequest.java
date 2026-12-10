package com.kovan.shop.catalog.api.admin.dto;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.ALT_TEXT_MAX;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** PATCH /admin/images/{id} (spec §6). */
public record ImageUpdateRequest(
        @Schema(description = "Image description for screen readers; empty clears it") @Size(max = ALT_TEXT_MAX)
        String altText) {

    public ImageUpdateRequest {
        altText = Texts.stripToNull(altText);
    }
}
