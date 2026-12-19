package com.kovan.shop.catalog.infrastructure.seed;

import com.kovan.shop.catalog.application.image.ImageKeys;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductImage;
import com.kovan.shop.catalog.domain.ProductSlugs;
import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductImageRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.ProductVariantRepository;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedCategory;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedProduct;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedVariant;
import com.kovan.shop.catalog.infrastructure.seed.SeedImages.SeedImage;
import com.kovan.shop.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills a developer database with the sample catalog of {@link SeedCatalog} at startup (spec F2 §12). Off unless
 * {@value #PROPERTY} is true, which only application-local.yml sets; outside the local profile the bean does not
 * exist at all, whatever the property says.
 *
 * <p>The database may already hold a catalog entered by hand, so the seed only adds and never changes or deletes:
 *
 * <ul>
 *   <li>A category whose slug exists is used as it is.
 *   <li>A product whose slug exists, or one of whose SKUs exists, is skipped entirely.
 *   <li>Everything else is created, so a second run creates nothing.
 * </ul>
 *
 * Each product is one transaction: its rows, and its pictures written through {@link FileStorage} with
 * {@link ImageKeys} keys like an admin upload. If the transaction rolls back, its files are deleted again. A product
 * that fails is logged and the others are still seeded. No {@code CatalogAdminAction} is published: there is no admin
 * behind the seed.
 */
@Component
@Profile("local")
@ConditionalOnBooleanProperty(LocalCatalogSeeder.PROPERTY)
class LocalCatalogSeeder implements ApplicationRunner {

    static final String PROPERTY = "app.seed.catalog";

    private static final Logger log = LoggerFactory.getLogger(LocalCatalogSeeder.class);

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final ProductImageRepository images;
    private final FileStorage storage;
    private final TransactionTemplate transaction;
    private final Clock clock;

    LocalCatalogSeeder(
            CategoryRepository categories,
            ProductRepository products,
            ProductVariantRepository variants,
            ProductImageRepository images,
            FileStorage storage,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.categories = categories;
        this.products = products;
        this.variants = variants;
        this.images = images;
        this.storage = storage;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** What one run did. Products of a category that could not be created count as failed. */
    record Result(
            int categoriesCreated,
            int categoriesReused,
            int productsCreated,
            int productsSkipped,
            int productsFailed,
            int imagesCreated) {}

    @Override
    public void run(ApplicationArguments args) {
        seed();
    }

    Result seed() {
        // The database keeps microseconds; created_at is staggered so that "newest" follows the seed's order.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);

        Map<String, UUID> categoryIds = new HashMap<>();
        int categoriesCreated = 0;
        int categoriesReused = 0;
        for (SeedCategory seed : SeedCatalog.CATEGORIES) {
            try {
                CategoryOutcome outcome = transaction.execute(status -> seedCategory(seed, now));
                categoryIds.put(seed.slug(), outcome.id());
                if (outcome.created()) {
                    categoriesCreated++;
                } else {
                    categoriesReused++;
                }
            } catch (RuntimeException ex) {
                log.warn("Catalog seed: category {} could not be created", seed.slug(), ex);
            }
        }

        int productsCreated = 0;
        int productsSkipped = 0;
        int productsFailed = 0;
        int imagesCreated = 0;
        List<SeedProduct> seeds = SeedCatalog.PRODUCTS;
        for (int index = 0; index < seeds.size(); index++) {
            SeedProduct seed = seeds.get(index);
            UUID categoryId = categoryIds.get(seed.categorySlug());
            if (categoryId == null) {
                productsFailed++;
                continue;
            }
            Instant createdAt = now.minus(Duration.ofMinutes(index));
            try {
                Integer added = transaction.execute(status -> seedProduct(seed, categoryId, createdAt));
                if (added == null) {
                    productsSkipped++;
                } else {
                    productsCreated++;
                    imagesCreated += added;
                }
            } catch (RuntimeException ex) {
                productsFailed++;
                log.warn("Catalog seed: product {} could not be created", seed.slug(), ex);
            }
        }

        Result result = new Result(
                categoriesCreated, categoriesReused, productsCreated, productsSkipped, productsFailed, imagesCreated);
        log.info(
                "Catalog seed: categories created {}, reused {}; products created {}, skipped {}, failed {};"
                        + " images created {}",
                result.categoriesCreated(),
                result.categoriesReused(),
                result.productsCreated(),
                result.productsSkipped(),
                result.productsFailed(),
                result.imagesCreated());
        return result;
    }

    private record CategoryOutcome(UUID id, boolean created) {}

    private CategoryOutcome seedCategory(SeedCategory seed, Instant now) {
        return categories
                .findIdBySlug(SeedCatalog.LOCALE, seed.slug())
                .map(id -> new CategoryOutcome(id, false))
                .orElseGet(() -> {
                    Category category = new Category(seed.sortOrder(), true, now);
                    category.translate(SeedCatalog.LOCALE, seed.slug(), seed.name(), seed.description(), now);
                    categories.saveAndFlush(category);
                    return new CategoryOutcome(category.getId(), true);
                });
    }

    /** @return the number of images added, or null if the product was skipped */
    private Integer seedProduct(SeedProduct seed, UUID categoryId, Instant createdAt) {
        if (ProductSlugs.isReserved(seed.slug()) || products.existsSlug(SeedCatalog.LOCALE, seed.slug())) {
            log.debug("Catalog seed: product {} skipped, its slug is taken", seed.slug());
            return null;
        }
        for (SeedVariant variant : seed.variants()) {
            if (variants.existsBySku(variant.sku())) {
                log.debug("Catalog seed: product {} skipped, SKU {} is taken", seed.slug(), variant.sku());
                return null;
            }
        }

        Product product = new Product(
                categories.getReferenceById(categoryId),
                seed.type(),
                seed.originRegion(),
                seed.harvestYear(),
                SeedCatalog.TAX_RATE,
                seed.featured(),
                createdAt);
        product.translate(
                SeedCatalog.LOCALE,
                seed.slug(),
                seed.name(),
                seed.shortDescription(),
                seed.description(),
                seed.usageWarnings(),
                seed.storageInfo(),
                createdAt);
        List<SeedVariant> seedVariants = seed.variants();
        for (int position = 0; position < seedVariants.size(); position++) {
            SeedVariant variant = seedVariants.get(position);
            product.addVariant(
                    variant.sku(),
                    variant.weightGrams(),
                    variant.volumeMl(),
                    variant.packaging(),
                    variant.price(),
                    variant.compareAtPrice(),
                    variant.stock(),
                    variant.lowStockThreshold(),
                    position,
                    createdAt);
        }
        if (seed.active()) {
            product.activate(createdAt);
        }
        products.saveAndFlush(product);

        List<String> storedKeys = new ArrayList<>();
        deleteFilesUnlessCommitted(storedKeys);
        List<SeedImage> pictures = SeedImages.of(seed);
        for (int position = 0; position < pictures.size(); position++) {
            SeedImage picture = pictures.get(position);
            String key = ImageKeys.newKey(product.getId(), picture.type());
            storedKeys.add(key);
            storage.put(
                    key,
                    new ByteArrayInputStream(picture.bytes()),
                    picture.bytes().length,
                    picture.type().mediaType());
            images.save(ProductImage.of(product, key, picture.altText(), position, createdAt));
        }
        images.flush();
        return pictures.size();
    }

    /** The rows roll back with the transaction, the files do not: remove them then, as the upload path does. */
    private void deleteFilesUnlessCommitted(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_ROLLED_BACK) {
                    return;
                }
                for (String key : keys) {
                    try {
                        storage.delete(key);
                    } catch (RuntimeException ex) {
                        log.warn("Catalog seed: image file {} could not be deleted after a rollback", key, ex);
                    }
                }
            }
        });
    }
}
