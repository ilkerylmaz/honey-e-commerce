package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import com.kovan.shop.catalog.application.StorefrontViews.CategoryView;
import com.kovan.shop.catalog.application.StorefrontViews.ProductDetailView;
import com.kovan.shop.catalog.application.StorefrontViews.ProductFiltersView;
import com.kovan.shop.catalog.application.StorefrontViews.ProductSummaryView;
import com.kovan.shop.catalog.application.StorefrontViews.VariantView;
import com.kovan.shop.catalog.domain.ProductSort;
import com.kovan.shop.catalog.infrastructure.StorefrontCriteria;
import com.kovan.shop.catalog.infrastructure.StorefrontQueries;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.FilterValuesRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ImageRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.PageRows;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ProductDetailRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ProductRow;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storefront catalog (spec F2 §5, §5.1). Only sellable products are visible: active, in an active category, with an
 * active variant. A product page costs three statements, a list page at most four (category, similarity threshold,
 * page, total), whatever its size.
 */
@Service
public class CatalogReadService {

    /** errors[].code of {@code sort=relevance} without {@code q} (spec §5.1 "Arama" 4). */
    public static final String SORT_REQUIRES_QUERY = "SORT_REQUIRES_QUERY";

    private final StorefrontQueries queries;
    private final ImageUrls imageUrls;

    CatalogReadService(StorefrontQueries queries, ImageUrls imageUrls) {
        this.queries = queries;
        this.imageUrls = imageUrls;
    }

    @Transactional(readOnly = true)
    public List<CategoryView> listCategories() {
        return queries.findActiveCategories().stream()
                .map(row -> new CategoryView(row.id(), row.slug(), row.name(), row.description(), row.productCount()))
                .toList();
    }

    /**
     * @throws FieldValidationException {@code sort} is relevance without {@code q}
     * @throws DomainException 404 RESOURCE_NOT_FOUND for an unknown or inactive category
     */
    @Transactional(readOnly = true)
    public Page<ProductSummaryView> searchProducts(ProductQuery query) {
        ProductSort sort = query.sort();
        if (sort == null) {
            sort = query.q() == null ? ProductSort.featured : ProductSort.relevance;
        } else if (sort == ProductSort.relevance && query.q() == null) {
            throw new FieldValidationException("sort", SORT_REQUIRES_QUERY);
        }
        UUID categoryId = categoryId(query.categorySlug());
        PageRows<ProductRow> rows = queries.findProducts(new StorefrontCriteria(
                categoryId,
                query.types(),
                query.weights(),
                query.packagings(),
                query.origins(),
                query.harvestYears(),
                query.featuredOnly(),
                query.q(),
                sort,
                query.page(),
                query.size()));
        List<ProductSummaryView> content =
                rows.content().stream().map(this::summary).toList();
        return new PageImpl<>(content, PageRequest.of(query.page(), query.size()), rows.total());
    }

    /** Filter values of the sellable products of a category (null: all) and types (empty: all). */
    @Transactional(readOnly = true)
    public ProductFiltersView productFilters(String categorySlug, List<ProductType> types) {
        FilterValuesRow row =
                queries.findFilterValues(categoryId(categorySlug), types == null ? List.of() : List.copyOf(types));
        return new ProductFiltersView(row.types(), row.weights(), row.packagings(), row.origins(), row.harvestYears());
    }

    /** @throws DomainException 404 RESOURCE_NOT_FOUND unless the product is sellable */
    @Transactional(readOnly = true)
    public ProductDetailView product(String slug) {
        ProductDetailRow row = queries.findProduct(slug).orElseThrow(CatalogReadService::notFound);
        UUID productId = row.summary().id();
        List<VariantView> variants = queries.findActiveVariants(productId).stream()
                .map(variant -> new VariantView(
                        variant.id(),
                        variant.sku(),
                        variant.weightGrams(),
                        variant.volumeMl(),
                        variant.packaging(),
                        variant.price(),
                        variant.compareAtPrice(),
                        StockStatus.ofVariant(variant.stockQuantity(), variant.lowStockThreshold())))
                .toList();
        List<ImageView> images = queries.findImages(productId).stream()
                .map(image -> imageUrls.view(image.id(), image.storageKey(), image.altText(), image.sortOrder()))
                .toList();
        return new ProductDetailView(
                summary(row.summary()),
                row.description(),
                row.originRegion(),
                row.harvestYear(),
                row.storageInfo(),
                row.usageWarnings(),
                images,
                variants);
    }

    private UUID categoryId(String slug) {
        if (slug == null || slug.isBlank()) {
            // An empty category= is no filter, on purpose (a cleared filter may still send the parameter).
            return null;
        }
        return queries.findActiveCategoryId(slug.strip()).orElseThrow(CatalogReadService::notFound);
    }

    ProductSummaryView summary(ProductRow row) {
        ImageRow cover = row.cover();
        return new ProductSummaryView(
                row.id(),
                row.slug(),
                row.name(),
                row.shortDescription(),
                row.productType(),
                row.categorySlug(),
                row.categoryName(),
                cover == null
                        ? null
                        : imageUrls.view(cover.id(), cover.storageKey(), cover.altText(), cover.sortOrder()),
                row.priceFrom(),
                row.compareAtPriceFrom(),
                row.activeVariantCount() > 1,
                row.singleVariantId(),
                StockStatus.ofProduct(row.anyActiveVariantInStock()),
                row.featured());
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }
}
