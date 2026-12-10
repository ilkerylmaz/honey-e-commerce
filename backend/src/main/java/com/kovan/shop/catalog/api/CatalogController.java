package com.kovan.shop.catalog.api;

import com.kovan.shop.catalog.api.dto.CategoryResponse;
import com.kovan.shop.catalog.api.dto.ProductDetailResponse;
import com.kovan.shop.catalog.api.dto.ProductFilterParams;
import com.kovan.shop.catalog.api.dto.ProductFiltersResponse;
import com.kovan.shop.catalog.api.dto.ProductSearchParams;
import com.kovan.shop.catalog.api.dto.ProductSummaryResponse;
import com.kovan.shop.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The storefront catalog (spec F2 §5). Public: no token needed, an Authorization header is ignored. Only sellable
 * content is visible (spec §5.1); texts come from the tr translation.
 */
@RestController
@RequestMapping(CatalogController.PATH)
@Tag(name = "catalog")
class CatalogController {

    static final String PATH = "/api/v1";

    @Operation(summary = "List the categories", description = "Active categories by sortOrder.")
    @ApiResponse(responseCode = "200", description = "OK")
    @GetMapping("/categories")
    List<CategoryResponse> listCategories() {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }

    @Operation(
            summary = "List or search the products",
            description = "Sellable products. Several values of one filter are OR'ed, different filters AND'ed;"
                    + " weight and packaging must hold for the same variant. Default sort: relevance with q,"
                    + " featured without.")
    @ApiResponse(responseCode = "200", description = "OK; an empty page when nothing matches")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (q shorter than 2 or longer than 100, size outside 1-48, negative page,"
                    + " unknown type or packaging, sort=relevance without q)")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or inactive category)")
    @GetMapping("/products")
    PageResponse<ProductSummaryResponse> searchProducts(@ParameterObject @Valid ProductSearchParams params) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }

    @Operation(
            summary = "Filter values of a selection",
            description = "Values that sellable products of the category and types actually have.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (unknown type)")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or inactive category)")
    @GetMapping("/products/filters")
    ProductFiltersResponse getProductFilters(@ParameterObject @Valid ProductFilterParams params) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }

    @Operation(summary = "Get a product", description = "Images in order and the active variants.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or not sellable)")
    @GetMapping("/products/{slug}")
    ProductDetailResponse getProduct(@PathVariable String slug) {
        throw new UnsupportedOperationException("Not implemented yet (F2 2.3)");
    }
}
