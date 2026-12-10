package com.kovan.shop.catalog.api.admin;

import com.kovan.shop.catalog.api.admin.dto.AdminVariantResponse;
import com.kovan.shop.catalog.api.admin.dto.StockUpdateRequest;
import com.kovan.shop.catalog.api.admin.dto.VariantCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.VariantUpdateRequest;
import com.kovan.shop.common.api.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Variant management and stock (spec F2 §6). Variants are never deleted, only deactivated. */
@RestController
@RequestMapping(AdminCatalogPaths.ADMIN)
@PreAuthorize(AdminCatalogPaths.CATALOG_WRITE)
@Tag(name = AdminCatalogPaths.TAG)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminVariantController {

    static final String VARIANTS = AdminCatalogPaths.ADMIN + "/variants";

    @Operation(summary = "Add a variant to a product")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (COMPARE_AT_PRICE_NOT_GREATER, VARIANT_SIZE_REQUIRED)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (product)")
    @ApiResponse(responseCode = "409", description = "SKU_TAKEN, VARIANT_DUPLICATE")
    @PostMapping(path = "/products/{productId}/variants", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AdminVariantResponse> adminCreateVariant(
            @PathVariable UUID productId, @Valid @RequestBody VariantCreateRequest request) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }

    @Operation(
            summary = "Update a variant",
            description = "Price, size, packaging and activity. Deactivating the last active variant takes the product"
                    + " off the storefront.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (COMPARE_AT_PRICE_NOT_GREATER, VARIANT_SIZE_REQUIRED)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "SKU_TAKEN, VARIANT_DUPLICATE, CONCURRENT_MODIFICATION")
    @PutMapping(path = "/variants/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminVariantResponse adminUpdateVariant(@PathVariable UUID id, @Valid @RequestBody VariantUpdateRequest request) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }

    @Operation(summary = "Set the stock of a variant", description = "An absolute value, 0-1 000 000.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "CONCURRENT_MODIFICATION")
    @PutMapping(path = "/variants/{id}/stock", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminVariantResponse adminSetVariantStock(@PathVariable UUID id, @Valid @RequestBody StockUpdateRequest request) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }
}
