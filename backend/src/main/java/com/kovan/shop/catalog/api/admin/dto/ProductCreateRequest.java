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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * POST /admin/products (spec §6). The product starts inactive; PATCH .../active publishes it once it has an active
 * variant. Variants may be sent along or added later.
 */
public record ProductCreateRequest(
        @NotNull UUID categoryId,
        @NotNull ProductType productType,

        @Schema(description = "VAT percent: 0, 1, 10 or 20 (TAX_RATE_INVALID otherwise)") @NotNull @TaxRate
        Integer taxRate,

        @Size(max = 100) String originRegion,
        @Min(1900) @Max(2100) Integer harvestYear,

        @Schema(description = "Default false") @JsonProperty("isFeatured")
        Boolean isFeatured,

        @Schema(description = "Exactly the key tr (LOCALE_UNSUPPORTED otherwise)") @NotNull @SupportedLocales
        Map<String, @NotNull @Valid ProductTranslationRequest> translations,

        @Size(max = 50) List<@Valid @NotNull VariantCreateRequest> variants) {

    public ProductCreateRequest {
        originRegion = Texts.stripToNull(originRegion);
    }
}
