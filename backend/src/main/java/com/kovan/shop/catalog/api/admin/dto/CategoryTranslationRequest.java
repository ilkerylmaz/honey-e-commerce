package com.kovan.shop.catalog.api.admin.dto;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SLUG_MAX;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SLUG_PATTERN;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Texts of a category in one locale (spec §6). Texts are trimmed; an empty description counts as none. */
public record CategoryTranslationRequest(
        @Schema(description = "Lower-case words joined by hyphens, unique per locale")
        @NotBlank
        @Size(max = SLUG_MAX)
        @Pattern(regexp = SLUG_PATTERN)
        String slug,

        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description) {

    public CategoryTranslationRequest {
        slug = Texts.strip(slug);
        name = Texts.strip(name);
        description = Texts.stripToNull(description);
    }
}
