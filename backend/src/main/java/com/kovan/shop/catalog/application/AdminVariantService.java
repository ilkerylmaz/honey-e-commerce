package com.kovan.shop.catalog.application;

import static com.kovan.shop.catalog.application.AdminWrites.state;

import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.application.AdminCommands.VariantChange;
import com.kovan.shop.catalog.application.AdminCommands.VariantCommand;
import com.kovan.shop.catalog.application.AdminViews.AdminVariantView;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductVariant;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.ProductVariantRepository;
import com.kovan.shop.common.domain.ErrorCodes;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Variants and their stock (spec F2 §3, §6, §6.1). SKUs are unique (409 SKU_TAKEN) and a product has one variant per
 * size and packaging, empty values counting as equal (409 VARIANT_DUPLICATE). Stock is set to an absolute value. Edits
 * carry the variant's version. Deactivating the last active variant is allowed. Every write publishes a
 * CatalogAdminAction; a stock change carries the quantity before and after.
 */
@Service
public class AdminVariantService {

    private static final Logger log = LoggerFactory.getLogger(AdminVariantService.class);

    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final AdminWrites writes;
    private final Clock clock;

    AdminVariantService(
            ProductRepository products, ProductVariantRepository variants, AdminWrites writes, Clock clock) {
        this.products = products;
        this.variants = variants;
        this.writes = writes;
        this.clock = clock;
    }

    /** Size and packaging of a variant, compared like product_variants_size_uk (NULLS NOT DISTINCT). */
    record SizeKey(Integer weightGrams, Integer volumeMl, Packaging packaging) {

        static SizeKey of(ProductVariant variant) {
            return new SizeKey(variant.getWeightGrams(), variant.getVolumeMl(), variant.getPackaging());
        }
    }

    /** Active from the start. */
    @Transactional
    public AdminVariantView create(UUID actor, UUID productId, VariantCommand command) {
        Product product = products.findById(productId).orElseThrow(AdminWrites::notFound);
        if (variants.existsBySku(command.sku())) {
            throw AdminWrites.conflict(ErrorCodes.SKU_TAKEN);
        }
        checkSize(product, new SizeKey(command.weightGrams(), command.volumeMl(), command.packaging()), null);
        ProductVariant variant = product.addVariant(
                command.sku(),
                command.weightGrams(),
                command.volumeMl(),
                command.packaging(),
                command.price(),
                command.compareAtPrice(),
                command.stockQuantity(),
                command.lowStockThreshold(),
                command.sortOrder(),
                AdminWrites.now(clock));
        try {
            variants.saveAndFlush(variant);
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translate(ex);
        }
        writes.publish(
                actor,
                Action.VARIANT_CREATED,
                EntityType.VARIANT,
                variant.getId(),
                AdminLabels.of(variant),
                null,
                snapshot(variant));
        log.info("Variant {} of product {} created by {}", variant.getId(), productId, actor);
        return AdminVariantView.of(variant);
    }

    @Transactional
    public AdminVariantView update(UUID actor, UUID variantId, VariantChange change, long version) {
        ProductVariant variant = variants.findById(variantId).orElseThrow(AdminWrites::notFound);
        AdminWrites.checkVersion(variant.getVersion(), version);
        if (variants.existsBySkuAndIdNot(change.sku(), variantId)) {
            throw AdminWrites.conflict(ErrorCodes.SKU_TAKEN);
        }
        checkSize(
                variant.getProduct(),
                new SizeKey(change.weightGrams(), change.volumeMl(), change.packaging()),
                variantId);
        Map<String, Object> before = snapshot(variant);
        variant.update(
                change.sku(),
                change.weightGrams(),
                change.volumeMl(),
                change.packaging(),
                change.price(),
                change.compareAtPrice(),
                change.lowStockThreshold(),
                change.sortOrder(),
                change.active(),
                AdminWrites.now(clock));
        try {
            variants.flush();
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translate(ex);
        }
        writes.publish(
                actor,
                Action.VARIANT_UPDATED,
                EntityType.VARIANT,
                variantId,
                AdminLabels.of(variant),
                before,
                snapshot(variant));
        log.info("Variant {} updated by {}", variantId, actor);
        return AdminVariantView.of(variant);
    }

    /** Absolute assignment (spec §3 "Stok güncelleme"). */
    @Transactional
    public AdminVariantView setStock(UUID actor, UUID variantId, int quantity, long version) {
        ProductVariant variant = variants.findById(variantId).orElseThrow(AdminWrites::notFound);
        AdminWrites.checkVersion(variant.getVersion(), version);
        int before = variant.getStockQuantity();
        Instant now = AdminWrites.now(clock);
        variant.changeStock(quantity, now);
        variants.flush();
        writes.publish(
                actor,
                Action.VARIANT_STOCK_CHANGED,
                EntityType.VARIANT,
                variantId,
                AdminLabels.of(variant),
                state("stockQuantity", before),
                state("stockQuantity", quantity));
        log.info("Stock of variant {} set by {}", variantId, actor);
        return AdminVariantView.of(variant);
    }

    private static void checkSize(Product product, SizeKey size, UUID exceptVariantId) {
        boolean taken = product.getVariants().stream()
                .filter(other -> !other.getId().equals(exceptVariantId))
                .anyMatch(other -> SizeKey.of(other).equals(size));
        if (taken) {
            throw AdminWrites.conflict(ErrorCodes.VARIANT_DUPLICATE);
        }
    }

    static Map<String, Object> snapshot(ProductVariant variant) {
        return state(
                "productId", variant.getProduct().getId(),
                "sku", variant.getSku(),
                "weightGrams", variant.getWeightGrams(),
                "volumeMl", variant.getVolumeMl(),
                "packaging", variant.getPackaging(),
                "price", variant.getPrice(),
                "compareAtPrice", variant.getCompareAtPrice(),
                "stockQuantity", variant.getStockQuantity(),
                "lowStockThreshold", variant.getLowStockThreshold(),
                "sortOrder", variant.getSortOrder(),
                "isActive", variant.isActive());
    }
}
