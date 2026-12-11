package com.kovan.shop.catalog.api.admin;

import com.kovan.shop.catalog.api.admin.dto.AdminProductResponse;
import com.kovan.shop.catalog.api.admin.dto.AdminProductSearchParams;
import com.kovan.shop.catalog.api.admin.dto.AdminProductSummaryResponse;
import com.kovan.shop.catalog.api.admin.dto.ProductActiveRequest;
import com.kovan.shop.catalog.api.admin.dto.ProductCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.ProductUpdateRequest;
import com.kovan.shop.catalog.api.validation.PlainText;
import com.kovan.shop.catalog.application.AdminCommands.AdminProductQuery;
import com.kovan.shop.catalog.application.AdminProductService;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Product management (spec F2 §6). Inactive products are included; nothing is ever deleted. */
@RestController
@RequestMapping(AdminProductController.PATH)
@PreAuthorize(AdminCatalogPaths.CATALOG_WRITE)
@Tag(name = AdminCatalogPaths.TAG)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminProductController {

    static final String PATH = AdminCatalogPaths.ADMIN + "/products";

    private final AdminProductService products;

    AdminProductController(AdminProductService products) {
        this.products = products;
    }

    @Operation(summary = "List the products", description = "Inactive ones included, newest first.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    PageResponse<AdminProductSummaryResponse> adminListProducts(
            @ParameterObject @Valid AdminProductSearchParams params) {
        PlainText.requireLine("q", params.q());
        AdminProductQuery query = new AdminProductQuery(
                params.q(),
                params.category(),
                params.status(),
                params.page() == null ? 0 : params.page(),
                params.size() == null ? AdminProductSearchParams.DEFAULT_SIZE : params.size());
        return PageResponse.of(products.list(query), AdminMapping::productSummary);
    }

    @Operation(summary = "Get a product", description = "Texts, all variants with stock, images and version.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @GetMapping("/{id}")
    AdminProductResponse adminGetProduct(@PathVariable UUID id) {
        return AdminMapping.product(products.get(id));
    }

    @Operation(
            summary = "Create a product",
            description = "Starts inactive; variants may be sent along. Activate with PATCH .../active.")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (LOCALE_UNSUPPORTED, TAX_RATE_INVALID, COMPARE_AT_PRICE_NOT_GREATER,"
                    + " VARIANT_SIZE_REQUIRED; unknown categoryId)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "409", description = "PRODUCT_SLUG_TAKEN, SKU_TAKEN, VARIANT_DUPLICATE")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AdminProductResponse> adminCreateProduct(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ProductCreateRequest request) {
        AdminProductResponse created = AdminMapping.product(products.create(
                AdminActor.userId(principal),
                AdminMapping.productCommand(
                        request.categoryId(),
                        request.productType(),
                        request.taxRate(),
                        request.originRegion(),
                        request.harvestYear(),
                        Boolean.TRUE.equals(request.isFeatured()),
                        request.translations()),
                AdminMapping.variantCommands(request.variants())));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @Operation(summary = "Update a product", description = "Product fields and texts.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (LOCALE_UNSUPPORTED, TAX_RATE_INVALID; unknown categoryId)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PRODUCT_SLUG_TAKEN, CONCURRENT_MODIFICATION")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminProductResponse adminUpdateProduct(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody ProductUpdateRequest request) {
        return AdminMapping.product(products.update(
                AdminActor.userId(principal),
                id,
                AdminMapping.productCommand(
                        request.categoryId(),
                        request.productType(),
                        request.taxRate(),
                        request.originRegion(),
                        request.harvestYear(),
                        request.isFeatured(),
                        request.translations()),
                request.version()));
    }

    @Operation(
            summary = "Activate or deactivate a product",
            description = "Only a product with an active variant can be activated.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PRODUCT_NO_ACTIVE_VARIANT, CONCURRENT_MODIFICATION")
    @PatchMapping(path = "/{id}/active", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminProductResponse adminSetProductActive(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody ProductActiveRequest request) {
        return AdminMapping.product(
                products.setActive(AdminActor.userId(principal), id, request.isActive(), request.version()));
    }
}
