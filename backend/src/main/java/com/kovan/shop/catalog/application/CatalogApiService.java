package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.catalog.CatalogImage;
import com.kovan.shop.catalog.LowStock;
import com.kovan.shop.catalog.ProductCard;
import com.kovan.shop.catalog.StockStatus;
import com.kovan.shop.catalog.VariantSnapshot;
import com.kovan.shop.catalog.application.StorefrontViews.ProductSummaryView;
import com.kovan.shop.catalog.infrastructure.LowStockQueries;
import com.kovan.shop.catalog.infrastructure.StockRepository;
import com.kovan.shop.catalog.infrastructure.StorefrontQueries;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ImageRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.VariantSnapshotRow;
import com.kovan.shop.common.domain.ErrorCodes;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CatalogApi}. The reads are on top of the storefront queries, so that other modules see exactly what the
 * storefront shows.
 */
@Service
class CatalogApiService implements CatalogApi {

    private final StorefrontQueries queries;
    private final CatalogReadService catalog;
    private final ImageUrls imageUrls;
    private final StockRepository stock;
    private final LowStockQueries lowStock;
    private final Clock clock;

    CatalogApiService(
            StorefrontQueries queries,
            CatalogReadService catalog,
            ImageUrls imageUrls,
            StockRepository stock,
            LowStockQueries lowStock,
            Clock clock) {
        this.queries = queries;
        this.catalog = catalog;
        this.imageUrls = imageUrls;
        this.stock = stock;
        this.lowStock = lowStock;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<VariantSnapshot> variants(Collection<UUID> variantIds) {
        if (variantIds.isEmpty()) {
            return List.of();
        }
        return queries.findVariants(Set.copyOf(variantIds)).stream()
                .map(this::snapshot)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VariantSnapshot> variantsBySku(Collection<String> skus) {
        if (skus.isEmpty()) {
            return List.of();
        }
        return queries.findVariantsBySku(Set.copyOf(skus)).stream()
                .map(this::snapshot)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductCard> productCards(Collection<UUID> productIds) {
        if (productIds.isEmpty()) {
            return List.of();
        }
        return queries.findProductsByIds(Set.copyOf(productIds)).stream()
                .map(catalog::summary)
                .map(CatalogApiService::card)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSellableProduct(UUID productId) {
        return queries.existsSellableProduct(productId);
    }

    @Override
    @Transactional(readOnly = true)
    public LowStock lowStock(int limit) {
        return lowStock.find(limit);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeStock(Map<UUID, Integer> changes) {
        Instant now = AdminWrites.now(clock);
        // By text, because that is how Postgres orders uuids; UUID.compareTo is signed and orders them differently.
        changes.entrySet().stream()
                .filter(change -> change.getValue() != 0)
                .sorted(Comparator.comparing(change -> change.getKey().toString()))
                .forEachOrdered(change -> {
                    if (!stock.change(change.getKey(), change.getValue(), now)) {
                        throw AdminWrites.conflict(ErrorCodes.CART_ITEM_OUT_OF_STOCK);
                    }
                });
    }

    private VariantSnapshot snapshot(VariantSnapshotRow row) {
        return new VariantSnapshot(
                row.variantId(),
                row.productId(),
                row.sku(),
                row.productType(),
                row.productSlug(),
                row.productName(),
                image(row.cover()),
                row.weightGrams(),
                row.volumeMl(),
                row.packaging(),
                row.originRegion(),
                row.price(),
                row.taxRate(),
                row.stockQuantity(),
                row.lowStockThreshold(),
                StockStatus.ofVariant(row.stockQuantity(), row.lowStockThreshold()),
                row.sellable());
    }

    private CatalogImage image(ImageRow cover) {
        return cover == null
                ? null
                : image(imageUrls.view(cover.id(), cover.storageKey(), cover.altText(), cover.sortOrder()));
    }

    private static CatalogImage image(ImageView cover) {
        return cover == null ? null : new CatalogImage(cover.url(), cover.altText());
    }

    private static ProductCard card(ProductSummaryView summary) {
        return new ProductCard(
                summary.id(),
                summary.slug(),
                summary.name(),
                summary.shortDescription(),
                summary.productType(),
                summary.categorySlug(),
                summary.categoryName(),
                image(summary.cover()),
                summary.priceFrom(),
                summary.compareAtPriceFrom(),
                summary.hasMultipleVariants(),
                summary.singleVariantId(),
                summary.stockStatus(),
                summary.featured());
    }
}
