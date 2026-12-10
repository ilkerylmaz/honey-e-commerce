package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.api.validation.SupportedLocales;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** PUT /admin/categories/{id} (spec §6): the create body and the version that was read. */
public record CategoryUpdateRequest(
        @Schema(description = "Position in the storefront, ascending") @NotNull @Min(0)
        Integer sortOrder,

        @NotNull @JsonProperty("isActive") Boolean isActive,

        @Schema(description = "Exactly the key tr (LOCALE_UNSUPPORTED otherwise)") @NotNull @SupportedLocales
        Map<String, @NotNull @Valid CategoryTranslationRequest> translations,

        @Schema(description = "Version that was read; a mismatch is 409 CONCURRENT_MODIFICATION") @NotNull
        Long version) {}
