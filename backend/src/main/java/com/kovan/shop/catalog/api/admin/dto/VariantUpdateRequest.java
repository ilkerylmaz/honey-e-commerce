package com.kovan.shop.catalog.api.admin.dto;

import static com.kovan.shop.catalog.api.validation.CatalogConstraints.PRICE_FRACTION_DIGITS;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.PRICE_INTEGER_DIGITS;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.PRICE_MIN_EXCLUSIVE;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SKU_MAX;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.SKU_PATTERN;
import static com.kovan.shop.catalog.api.validation.CatalogConstraints.STOCK_MAX;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.catalog.api.validation.CompareAtPriceGreater;
import com.kovan.shop.catalog.api.validation.PricedVariant;
import com.kovan.shop.catalog.api.validation.SizedVariant;
import com.kovan.shop.catalog.api.validation.VariantSizeRequired;
import com.kovan.shop.catalog.domain.Packaging;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * PUT /admin/variants/{id} (spec §6): price, size and packaging, activity. The stock has its own endpoint. Deactivating
 * the last active variant is allowed; the product then leaves the storefront (spec §6.1).
 */
@CompareAtPriceGreater
@VariantSizeRequired
public record VariantUpdateRequest(
        @Schema(description = "Upper-case letters, digits and hyphens")
        @NotBlank
        @Size(max = SKU_MAX)
        @Pattern(regexp = SKU_PATTERN)
        String sku,

        @Schema(description = "At least one of weightGrams and volumeMl (VARIANT_SIZE_REQUIRED)") @Positive
        Integer weightGrams,

        @Positive Integer volumeMl,
        Packaging packaging,

        @Schema(description = "VAT included")
        @NotNull
        @DecimalMin(value = PRICE_MIN_EXCLUSIVE, inclusive = false)
        @Digits(integer = PRICE_INTEGER_DIGITS, fraction = PRICE_FRACTION_DIGITS)
        BigDecimal price,

        @Schema(description = "Old price; empty or greater than price (COMPARE_AT_PRICE_NOT_GREATER)")
        @DecimalMin(value = PRICE_MIN_EXCLUSIVE, inclusive = false)
        @Digits(integer = PRICE_INTEGER_DIGITS, fraction = PRICE_FRACTION_DIGITS)
        BigDecimal compareAtPrice,

        @NotNull @Min(0) @Max(STOCK_MAX) Integer lowStockThreshold,

        @Schema(description = "Position among the variants, ascending") @NotNull @Min(0)
        Integer sortOrder,

        @NotNull @JsonProperty("isActive") Boolean isActive,

        @Schema(description = "Version that was read; a mismatch is 409 CONCURRENT_MODIFICATION") @NotNull
        Long version)
        implements PricedVariant, SizedVariant {

    public VariantUpdateRequest {
        sku = Texts.strip(sku);
    }
}
