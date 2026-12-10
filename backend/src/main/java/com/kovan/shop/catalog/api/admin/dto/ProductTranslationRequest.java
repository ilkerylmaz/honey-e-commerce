package com.kovan.shop.catalog.api.admin.dto;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SLUG_MAX;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SLUG_PATTERN;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Texts of a product in one locale (spec §6.2). Texts are trimmed; empty optional texts count as none. */
public record ProductTranslationRequest(
        @Schema(description = "Lower-case words joined by hyphens, unique per locale")
        @NotBlank
        @Size(max = SLUG_MAX)
        @Pattern(regexp = SLUG_PATTERN)
        String slug,

        @NotBlank @Size(max = 200) String name,
        @Size(max = 300) String shortDescription,

        @Schema(description = "Markdown, stored as plain text") @Size(max = 10_000)
        String description,

        @Size(max = 1000) String usageWarnings,
        @Size(max = 1000) String storageInfo) {

    public ProductTranslationRequest {
        slug = Texts.strip(slug);
        name = Texts.strip(name);
        shortDescription = Texts.stripToNull(shortDescription);
        description = Texts.stripToNull(description);
        usageWarnings = Texts.stripToNull(usageWarnings);
        storageInfo = Texts.stripToNull(storageInfo);
    }
}
