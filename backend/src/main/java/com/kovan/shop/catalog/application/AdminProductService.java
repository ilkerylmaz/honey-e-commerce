package com.kovan.shop.catalog.application;

import static com.kovan.shop.catalog.application.AdminWrites.state;

import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.catalog.application.AdminCommands.AdminProductQuery;
import com.kovan.shop.catalog.application.AdminCommands.ProductCommand;
import com.kovan.shop.catalog.application.AdminCommands.ProductTexts;
import com.kovan.shop.catalog.application.AdminCommands.VariantCommand;
import com.kovan.shop.catalog.application.AdminViews.AdminProductSummaryView;
import com.kovan.shop.catalog.application.AdminViews.AdminProductView;
import com.kovan.shop.catalog.application.AdminViews.AdminVariantView;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductSlugs;
import com.kovan.shop.catalog.domain.ProductTranslation;
import com.kovan.shop.catalog.domain.ProductVariant;
import com.kovan.shop.catalog.infrastructure.AdminProductQueries;
import com.kovan.shop.catalog.infrastructure.AdminProductQueries.AdminProductRow;
import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.ProductVariantRepository;
import com.kovan.shop.catalog.infrastructure.StorefrontQueries;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.PageRows;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Product management (spec F2 §6, §6.1). A new product is inactive; it can be activated once it has an active variant
 * (409 PRODUCT_NO_ACTIVE_VARIANT). Edits carry the version that was read (409 CONCURRENT_MODIFICATION otherwise). Slugs
 * are unique per locale and {@code filters} is reserved (409 PRODUCT_SLUG_TAKEN); an unknown category is a validation
 * error of {@code categoryId}. Every write publishes a CatalogAdminAction.
 */
@Service
public class AdminProductService {

    /** errors[].code of a categoryId that names no category. */
    public static final String CATEGORY_NOT_FOUND = "CATEGORY_NOT_FOUND";

    static final Comparator<ProductVariant> VARIANT_ORDER = Comparator.comparingInt(ProductVariant::getSortOrder)
            .thenComparing(ProductVariant::getCreatedAt)
            .thenComparing(variant -> String.valueOf(variant.getId()));

    private static final Logger log = LoggerFactory.getLogger(AdminProductService.class);

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final ProductVariantRepository variants;
    private final AdminProductQueries queries;
    private final ImageUrls imageUrls;
    private final AdminWrites writes;
    private final Clock clock;

    AdminProductService(
            ProductRepository products,
            CategoryRepository categories,
            ProductVariantRepository variants,
            AdminProductQueries queries,
            ImageUrls imageUrls,
            AdminWrites writes,
            Clock clock) {
        this.products = products;
        this.categories = categories;
        this.variants = variants;
        this.queries = queries;
        this.imageUrls = imageUrls;
        this.writes = writes;
        this.clock = clock;
    }

    /** Newest first; a page and its total in two statements. */
    @Transactional(readOnly = true)
    public Page<AdminProductSummaryView> list(AdminProductQuery query) {
        PageRows<AdminProductRow> rows =
                queries.findProducts(query.q(), query.categoryId(), query.status(), query.page(), query.size());
        List<AdminProductSummaryView> content = rows.content().stream()
                .map(row -> new AdminProductSummaryView(
                        row.id(),
                        row.name(),
                        row.slug(),
                        row.productType(),
                        row.categoryId(),
                        row.categoryName(),
                        row.active(),
                        row.featured(),
                        row.variantCount(),
                        row.totalStock(),
                        row.outOfStockVariantCount(),
                        row.cover() == null
                                ? null
                                : imageUrls.view(
                                        row.cover().id(),
                                        row.cover().storageKey(),
                                        row.cover().altText(),
                                        row.cover().sortOrder()),
                        row.updatedAt(),
                        row.version()))
                .toList();
        return new PageImpl<>(content, PageRequest.of(query.page(), query.size()), rows.total());
    }

    @Transactional(readOnly = true)
    public AdminProductView get(UUID productId) {
        return view(products.findById(productId).orElseThrow(AdminWrites::notFound));
    }

    /** Inactive, with the given variants (possibly none), which start active. */
    @Transactional
    public AdminProductView create(UUID actor, ProductCommand command, List<VariantCommand> newVariants) {
        requireTr(command);
        Category category = category(command.categoryId());
        checkSlugs(command, null);
        checkNewVariants(newVariants);
        Instant now = AdminWrites.now(clock);
        Product product = new Product(
                category,
                command.productType(),
                command.originRegion(),
                command.harvestYear(),
                command.taxRate(),
                command.featured(),
                now);
        translate(product, command, now);
        for (VariantCommand variant : newVariants) {
            product.addVariant(
                    variant.sku(),
                    variant.weightGrams(),
                    variant.volumeMl(),
                    variant.packaging(),
                    variant.price(),
                    variant.compareAtPrice(),
                    variant.stockQuantity(),
                    variant.lowStockThreshold(),
                    variant.sortOrder(),
                    now);
        }
        try {
            products.saveAndFlush(product);
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translateProductWrite(ex);
        }
        writes.publish(
                actor,
                Action.PRODUCT_CREATED,
                EntityType.PRODUCT,
                product.getId(),
                AdminLabels.of(product),
                null,
                snapshot(product));
        for (ProductVariant variant : product.getVariants()) {
            writes.publish(
                    actor,
                    Action.VARIANT_CREATED,
                    EntityType.VARIANT,
                    variant.getId(),
                    AdminLabels.of(variant),
                    null,
                    AdminVariantService.snapshot(variant));
        }
        log.info("Product {} created by {} with {} variants", product.getId(), actor, newVariants.size());
        return view(product);
    }

    /** Product fields and texts; variants, images and activity have their own operations. */
    @Transactional
    public AdminProductView update(UUID actor, UUID productId, ProductCommand command, long version) {
        requireTr(command);
        Product product = products.findById(productId).orElseThrow(AdminWrites::notFound);
        AdminWrites.checkVersion(product.getVersion(), version);
        Category category = category(command.categoryId());
        checkSlugs(command, productId);
        Map<String, Object> before = snapshot(product);
        Instant now = AdminWrites.now(clock);
        product.update(
                category,
                command.productType(),
                command.originRegion(),
                command.harvestYear(),
                command.taxRate(),
                command.featured(),
                now);
        translate(product, command, now);
        try {
            products.flush();
        } catch (DataIntegrityViolationException ex) {
            throw AdminWrites.translateProductWrite(ex);
        }
        writes.publish(
                actor,
                Action.PRODUCT_UPDATED,
                EntityType.PRODUCT,
                productId,
                AdminLabels.of(product),
                before,
                snapshot(product));
        log.info("Product {} updated by {}", productId, actor);
        return view(product);
    }

    /**
     * Setting the current state again changes nothing and publishes nothing. The active-variant check can race with a
     * concurrent deactivation of the last active variant; that is harmless: the storefront shows only sellable products
     * (an active variant is part of the rule, StorefrontQueries.SELLABLE), so such a product just stays hidden.
     */
    @Transactional
    public AdminProductView setActive(UUID actor, UUID productId, boolean active, long version) {
        Product product = products.findById(productId).orElseThrow(AdminWrites::notFound);
        AdminWrites.checkVersion(product.getVersion(), version);
        if (product.isActive() == active) {
            return view(product);
        }
        Instant now = AdminWrites.now(clock);
        if (active) {
            if (product.getVariants().stream().noneMatch(ProductVariant::isActive)) {
                throw AdminWrites.conflict(ErrorCodes.PRODUCT_NO_ACTIVE_VARIANT);
            }
            product.activate(now);
        } else {
            product.deactivate(now);
        }
        products.flush();
        writes.publish(
                actor,
                active ? Action.PRODUCT_ACTIVATED : Action.PRODUCT_DEACTIVATED,
                EntityType.PRODUCT,
                productId,
                AdminLabels.of(product),
                state("isActive", !active),
                state("isActive", active));
        log.info("Product {} {} by {}", productId, active ? "activated" : "deactivated", actor);
        return view(product);
    }

    AdminProductView view(Product product) {
        return new AdminProductView(
                product.getId(),
                product.getCategory().getId(),
                product.getProductType(),
                product.getTaxRate(),
                product.getOriginRegion(),
                product.getHarvestYear(),
                product.isActive(),
                product.isFeatured(),
                AdminProductView.texts(product.getTranslations()),
                product.getVariants().stream()
                        .sorted(VARIANT_ORDER)
                        .map(AdminVariantView::of)
                        .toList(),
                product.getImages().stream()
                        .sorted(Comparator.comparingInt(image -> image.getSortOrder()))
                        .map(imageUrls::view)
                        .toList(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }

    private Category category(UUID categoryId) {
        return categories
                .findById(categoryId)
                .orElseThrow(() -> new FieldValidationException("categoryId", CATEGORY_NOT_FOUND));
    }

    private void checkSlugs(ProductCommand command, UUID productId) {
        for (Map.Entry<String, ProductTexts> texts : command.translations().entrySet()) {
            String slug = texts.getValue().slug();
            boolean taken = ProductSlugs.isReserved(slug)
                    || (productId == null
                            ? products.existsSlug(texts.getKey(), slug)
                            : products.existsSlugOfOther(texts.getKey(), slug, productId));
            if (taken) {
                throw AdminWrites.conflict(ErrorCodes.PRODUCT_SLUG_TAKEN);
            }
        }
    }

    /** Unique SKUs, also among themselves, and one variant per size and packaging. */
    private void checkNewVariants(List<VariantCommand> newVariants) {
        Set<String> skus = new HashSet<>();
        Set<AdminVariantService.SizeKey> sizes = new HashSet<>();
        for (VariantCommand variant : newVariants) {
            if (!skus.add(variant.sku()) || variants.existsBySku(variant.sku())) {
                throw AdminWrites.conflict(ErrorCodes.SKU_TAKEN);
            }
            if (!sizes.add(
                    new AdminVariantService.SizeKey(variant.weightGrams(), variant.volumeMl(), variant.packaging()))) {
                throw AdminWrites.conflict(ErrorCodes.VARIANT_DUPLICATE);
            }
        }
    }

    private static void requireTr(ProductCommand command) {
        if (!command.translations().containsKey(StorefrontQueries.LOCALE)) {
            throw new FieldValidationException("translations", AdminCategoryService.LOCALE_UNSUPPORTED);
        }
    }

    private static void translate(Product product, ProductCommand command, Instant now) {
        command.translations()
                .forEach((locale, texts) -> product.translate(
                        locale,
                        texts.slug(),
                        texts.name(),
                        texts.shortDescription(),
                        texts.description(),
                        texts.usageWarnings(),
                        texts.storageInfo(),
                        now));
    }

    /** The product's own fields and tr texts; the audit log keeps only those that changed. */
    private static Map<String, Object> snapshot(Product product) {
        ProductTranslation tr = product.translation(StorefrontQueries.LOCALE).orElse(null);
        return state(
                "categoryId", product.getCategory().getId(),
                "productType", product.getProductType(),
                "taxRate", product.getTaxRate(),
                "originRegion", product.getOriginRegion(),
                "harvestYear", product.getHarvestYear(),
                "isActive", product.isActive(),
                "isFeatured", product.isFeatured(),
                "slug", tr == null ? null : tr.getSlug(),
                "name", tr == null ? null : tr.getName(),
                "shortDescription", tr == null ? null : tr.getShortDescription(),
                "description", tr == null ? null : tr.getDescription(),
                "usageWarnings", tr == null ? null : tr.getUsageWarnings(),
                "storageInfo", tr == null ? null : tr.getStorageInfo());
    }
}
