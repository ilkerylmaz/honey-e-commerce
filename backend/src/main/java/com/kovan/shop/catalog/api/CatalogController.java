package com.kovan.shop.catalog.api;

import com.kovan.shop.catalog.api.dto.CategoryRef;
import com.kovan.shop.catalog.api.dto.CategoryResponse;
import com.kovan.shop.catalog.api.dto.CoverImageResponse;
import com.kovan.shop.catalog.api.dto.ImageResponse;
import com.kovan.shop.catalog.api.dto.ProductDetailResponse;
import com.kovan.shop.catalog.api.dto.ProductFilterParams;
import com.kovan.shop.catalog.api.dto.ProductFiltersResponse;
import com.kovan.shop.catalog.api.dto.ProductSearchParams;
import com.kovan.shop.catalog.api.dto.ProductSummaryResponse;
import com.kovan.shop.catalog.api.dto.VariantResponse;
import com.kovan.shop.catalog.api.validation.CatalogConstraints;
import com.kovan.shop.catalog.application.CatalogReadService;
import com.kovan.shop.catalog.application.ProductQuery;
import com.kovan.shop.catalog.application.StorefrontViews.ProductDetailView;
import com.kovan.shop.catalog.application.StorefrontViews.ProductFiltersView;
import com.kovan.shop.catalog.application.StorefrontViews.ProductSummaryView;
import com.kovan.shop.common.api.PageResponse;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The storefront catalog (spec F2 §5). Public: no token needed, an Authorization header is ignored. Only sellable
 * content is visible (spec §5.1); texts come from the tr translation.
 *
 * <p>Browsers may keep the answers (spec F6 §5.2); CatalogCacheConfig adds the ETags. Errors are never kept: they do not
 * pass through here and get the {@code no-store} of Spring Security.
 */
@RestController
@RequestMapping(CatalogController.PATH)
@Tag(name = "catalog")
class CatalogController {

    static final String PATH = "/api/v1";

    /** Prices and stock: kept, but the server is asked each time whether they are still right. */
    private static final CacheControl ASK_EACH_TIME = CacheControl.noCache();

    /** What rarely changes. A new category may take this long to appear. */
    private static final CacheControl ONE_MINUTE =
            CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic();

    private final CatalogReadService catalog;
    private final CatalogRateLimits rateLimits;

    CatalogController(CatalogReadService catalog, CatalogRateLimits rateLimits) {
        this.catalog = catalog;
        this.rateLimits = rateLimits;
    }

    @Operation(summary = "List the categories", description = "Active categories by sortOrder.")
    @ApiResponse(responseCode = "200", description = "OK")
    @GetMapping("/categories")
    ResponseEntity<List<CategoryResponse>> listCategories() {
        List<CategoryResponse> categories = catalog.listCategories().stream()
                .map(category -> new CategoryResponse(
                        category.id(),
                        category.slug(),
                        category.name(),
                        category.description(),
                        category.productCount()))
                .toList();
        return ResponseEntity.ok().cacheControl(ONE_MINUTE).body(categories);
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
    ResponseEntity<PageResponse<ProductSummaryResponse>> searchProducts(
            @ParameterObject @Valid ProductSearchParams params, HttpServletRequest request) {
        StorefrontParams.checkCategory(params.category());
        StorefrontParams.checkValues("type", params.type());
        StorefrontParams.checkValues("weight", params.weight());
        StorefrontParams.checkValues("packaging", params.packaging());
        StorefrontParams.checkLines("origin", params.origin());
        StorefrontParams.checkValues("harvestYear", params.harvestYear());
        StorefrontParams.checkLine("q", params.q());
        if (params.q() != null) {
            rateLimits.search(request.getRemoteAddr());
        }
        ProductQuery query = new ProductQuery(
                params.category(),
                params.type(),
                params.weight(),
                params.packaging(),
                params.origin(),
                params.harvestYear(),
                Boolean.TRUE.equals(params.featured()),
                params.q(),
                params.sort(),
                params.page() == null ? 0 : params.page(),
                params.size() == null ? ProductSearchParams.DEFAULT_SIZE : params.size());
        return ResponseEntity.ok()
                .cacheControl(ASK_EACH_TIME)
                .body(PageResponse.of(catalog.searchProducts(query), CatalogController::summary));
    }

    @Operation(
            summary = "Filter values of a selection",
            description = "Values that sellable products of the category and types actually have.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (unknown type)")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or inactive category)")
    @GetMapping("/products/filters")
    ResponseEntity<ProductFiltersResponse> getProductFilters(@ParameterObject @Valid ProductFilterParams params) {
        StorefrontParams.checkCategory(params.category());
        StorefrontParams.checkValues("type", params.type());
        ProductFiltersView filters = catalog.productFilters(params.category(), params.type());
        return ResponseEntity.ok()
                .cacheControl(ONE_MINUTE)
                .body(new ProductFiltersResponse(
                        filters.types(),
                        filters.weights(),
                        filters.packagings(),
                        filters.origins(),
                        filters.harvestYears()));
    }

    @Operation(summary = "Get a product", description = "Images in order and the active variants.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or not sellable)")
    @GetMapping("/products/{slug}")
    ResponseEntity<ProductDetailResponse> getProduct(@PathVariable String slug) {
        if (!CatalogConstraints.isSlug(slug)) {
            // No product can have it: answered without asking the database.
            throw new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
        ProductDetailView detail = catalog.product(slug);
        ProductSummaryView summary = detail.summary();
        ProductDetailResponse product = new ProductDetailResponse(
                summary.id(),
                summary.slug(),
                summary.name(),
                summary.shortDescription(),
                summary.productType(),
                new CategoryRef(summary.categorySlug(), summary.categoryName()),
                summary.cover() == null ? null : CoverImageResponse.of(summary.cover()),
                summary.priceFrom(),
                summary.compareAtPriceFrom(),
                summary.hasMultipleVariants(),
                summary.stockStatus(),
                summary.featured(),
                detail.description(),
                detail.originRegion(),
                detail.harvestYear(),
                detail.storageInfo(),
                detail.usageWarnings(),
                detail.images().stream().map(ImageResponse::of).toList(),
                detail.variants().stream()
                        .map(variant -> new VariantResponse(
                                variant.id(),
                                variant.sku(),
                                variant.weightGrams(),
                                variant.volumeMl(),
                                variant.packaging(),
                                variant.price(),
                                variant.compareAtPrice(),
                                variant.stockStatus()))
                        .toList());
        return ResponseEntity.ok().cacheControl(ASK_EACH_TIME).body(product);
    }

    private static ProductSummaryResponse summary(ProductSummaryView summary) {
        return new ProductSummaryResponse(
                summary.id(),
                summary.slug(),
                summary.name(),
                summary.shortDescription(),
                summary.productType(),
                new CategoryRef(summary.categorySlug(), summary.categoryName()),
                summary.cover() == null ? null : CoverImageResponse.of(summary.cover()),
                summary.priceFrom(),
                summary.compareAtPriceFrom(),
                summary.hasMultipleVariants(),
                summary.singleVariantId(),
                summary.stockStatus(),
                summary.featured());
    }
}
