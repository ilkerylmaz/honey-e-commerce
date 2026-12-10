package com.kovan.shop.catalog.api.admin.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.api.validation.SupportedLocales;
import com.kovan.shop.catalog.api.validation.TaxRate;
import com.kovan.shop.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

/**
 * PUT /admin/products/{id} (spec §6): product fields and texts. Variants, images and activity have their own
 * endpoints.
 */
public record ProductUpdateRequest(
        @NotNull UUID categoryId,
        @NotNull ProductType productType,

        @Schema(description = "VAT percent: 0, 1, 10 or 20 (TAX_RATE_INVALID otherwise)") @NotNull @TaxRate
        Integer taxRate,

        @Size(max = 100) String originRegion,
        @Min(1900) @Max(2100) Integer harvestYear,
        @NotNull @JsonProperty("isFeatured") Boolean isFeatured,

        @Schema(description = "Exactly the key tr (LOCALE_UNSUPPORTED otherwise)") @NotNull @SupportedLocales
        Map<String, @NotNull @Valid ProductTranslationRequest> translations,

        @Schema(description = "Version that was read; a mismatch is 409 CONCURRENT_MODIFICATION") @NotNull
        Long version) {

    public ProductUpdateRequest {
        originRegion = Texts.stripToNull(originRegion);
    }
}
