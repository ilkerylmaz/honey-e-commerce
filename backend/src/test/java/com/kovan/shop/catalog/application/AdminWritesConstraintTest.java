package com.kovan.shop.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductType;
import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The lost-race path of the admin writes, made deterministic (spec F2 §6.1; review gap 2): each write here skips the
 * service's pre-check and lets the database refuse it, through the same repositories and flushes the services use.
 * The resulting {@link DataIntegrityViolationException} must be recognised by its constraint name, so a misspelled
 * name in {@link AdminWrites} fails this test instead of surfacing as a 500 under a real race.
 */
class AdminWritesConstraintTest extends IntegrationTest {

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private ProductRepository products;

    @Autowired
    private TransactionTemplate transaction;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    private UUID categoryId;
    private String categorySlug;
    private UUID productId;
    private String productSlug;
    private String sku;

    /** A category with one product that has a 250 g glass variant, committed. */
    @BeforeEach
    void existingCatalog() {
        categorySlug = "kat-" + UUID.randomUUID();
        productSlug = "urun-" + UUID.randomUUID();
        sku = "T-" + UUID.randomUUID().toString().toUpperCase();
        transaction.executeWithoutResult(status -> {
            Category category = new Category(0, true, now);
            category.translate("tr", categorySlug, "Kategori", null, now);
            categories.saveAndFlush(category);
            categoryId = category.getId();
            Product product = new Product(category, ProductType.HONEY, null, null, 1, false, now);
            product.translate("tr", productSlug, "Bal", null, null, null, null, now);
            addVariant(product, sku, 250, Packaging.GLASS);
            products.saveAndFlush(product);
            productId = product.getId();
        });
    }

    @Test
    void categorySlugKey() {
        DataIntegrityViolationException ex = violation(() -> {
            Category category = new Category(0, true, now);
            category.translate("tr", categorySlug, "Başka", null, now);
            categories.saveAndFlush(category);
        });

        assertConflict(AdminWrites.translate(ex), ErrorCodes.CATEGORY_SLUG_TAKEN);
    }

    @Test
    void productSlugKey() {
        DataIntegrityViolationException ex = violation(() -> {
            Product product = newProduct(categories.getReferenceById(categoryId));
            product.translate("tr", productSlug, "Başka", null, null, null, null, now);
            products.saveAndFlush(product);
        });

        assertConflict(AdminWrites.translateProductWrite(ex), ErrorCodes.PRODUCT_SLUG_TAKEN);
    }

    @Test
    void skuKey() {
        DataIntegrityViolationException ex = violation(() -> {
            Product product = newProduct(categories.getReferenceById(categoryId));
            product.translate("tr", "urun-" + UUID.randomUUID(), "Başka", null, null, null, null, now);
            addVariant(product, sku, 500, null);
            products.saveAndFlush(product);
        });

        assertConflict(AdminWrites.translate(ex), ErrorCodes.SKU_TAKEN);
    }

    @Test
    void variantSizeKey() {
        DataIntegrityViolationException ex = violation(() -> {
            Product product = products.findById(productId).orElseThrow();
            addVariant(product, "T-" + UUID.randomUUID().toString().toUpperCase(), 250, Packaging.GLASS);
            products.flush();
        });

        assertConflict(AdminWrites.translate(ex), ErrorCodes.VARIANT_DUPLICATE);
    }

    /** The category was deleted after the product write's pre-check found it. */
    @Test
    void categoryForeignKeyOnAProductWrite() {
        DataIntegrityViolationException ex = violation(() -> {
            Product product = newProduct(categories.getReferenceById(UUID.randomUUID()));
            product.translate("tr", "urun-" + UUID.randomUUID(), "Bal", null, null, null, null, now);
            products.saveAndFlush(product);
        });

        RuntimeException translated = AdminWrites.translateProductWrite(ex);
        assertThat(translated).isInstanceOf(FieldValidationException.class);
        FieldValidationException fieldError = (FieldValidationException) translated;
        assertThat(fieldError.field()).isEqualTo("categoryId");
        assertThat(fieldError.fieldCode()).isEqualTo(AdminProductService.CATEGORY_NOT_FOUND);
        assertThat(fieldError.code()).isEqualTo(ErrorCodes.VALIDATION_FAILED);
        // The generic translation leaves a foreign key alone: its meaning depends on the write.
        assertThat(AdminWrites.translate(ex)).isSameAs(ex);
    }

    /** A product was added after the delete's pre-check counted none. */
    @Test
    void categoryForeignKeyOnACategoryDelete() {
        DataIntegrityViolationException ex = violation(() -> {
            categories.delete(categories.findById(categoryId).orElseThrow());
            categories.flush();
        });

        assertConflict(AdminWrites.translateCategoryDelete(ex), ErrorCodes.CATEGORY_NOT_EMPTY);
    }

    private Product newProduct(Category category) {
        return new Product(category, ProductType.HONEY, null, null, 1, false, now);
    }

    private void addVariant(Product product, String variantSku, int weightGrams, Packaging packaging) {
        product.addVariant(variantSku, weightGrams, null, packaging, new BigDecimal("10.00"), null, 10, 5, 0, now);
    }

    /** Runs {@code write} in a transaction that is rolled back, and returns how the database refused it. */
    private DataIntegrityViolationException violation(Runnable write) {
        try {
            transaction.executeWithoutResult(status -> write.run());
        } catch (DataIntegrityViolationException ex) {
            return ex;
        }
        return fail("the database accepted the write");
    }

    private static void assertConflict(RuntimeException translated, String code) {
        assertThat(translated).isInstanceOf(DomainException.class);
        DomainException conflict = (DomainException) translated;
        assertThat(conflict.code()).isEqualTo(code);
        assertThat(conflict.status()).isEqualTo(HttpStatus.CONFLICT);
    }
}
