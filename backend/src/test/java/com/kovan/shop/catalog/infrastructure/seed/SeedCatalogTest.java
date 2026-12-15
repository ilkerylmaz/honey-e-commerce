package com.kovan.shop.catalog.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.api.validation.CatalogConstraints;
import com.kovan.shop.catalog.domain.ProductSlugs;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedCategory;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedProduct;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedVariant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The seed passes the same rules as an admin request (spec F2 §3, §4, §6.2), so the local catalog never holds what the
 * admin form could not save.
 */
class SeedCatalogTest {

    private static final BigDecimal PRICE_MAX = new BigDecimal("9999999.99");

    @Test
    void categoriesMatchTheFrontendPictures() {
        assertThat(SeedCatalog.CATEGORIES).extracting(SeedCategory::slug).containsExactly("bal", "polen", "propolis");
        for (SeedCategory category : SeedCatalog.CATEGORIES) {
            assertThat(CatalogConstraints.isSlug(category.slug())).isTrue();
            assertThat(category.name()).hasSizeBetween(1, 100);
            assertThat(category.description()).hasSizeLessThanOrEqualTo(500);
        }
    }

    @Test
    void productsFollowTheAdminRules() {
        Set<String> categorySlugs = new HashSet<>();
        SeedCatalog.CATEGORIES.forEach(category -> categorySlugs.add(category.slug()));
        Set<String> slugs = new HashSet<>();
        Set<String> skus = new HashSet<>();

        for (SeedProduct product : SeedCatalog.PRODUCTS) {
            assertThat(categorySlugs).contains(product.categorySlug());
            assertThat(CatalogConstraints.isSlug(product.slug()))
                    .as(product.slug())
                    .isTrue();
            assertThat(ProductSlugs.isReserved(product.slug())).isFalse();
            assertThat(slugs.add(product.slug()))
                    .as("unique slug %s", product.slug())
                    .isTrue();
            assertThat(product.name()).hasSizeBetween(1, 200);
            assertThat(product.shortDescription()).hasSizeLessThanOrEqualTo(300);
            assertThat(product.description()).hasSizeLessThanOrEqualTo(10_000);
            assertThat(product.storageInfo()).hasSizeLessThanOrEqualTo(1000);
            assertThat(product.usageWarnings()).hasSizeLessThanOrEqualTo(1000);
            if (product.originRegion() != null) {
                assertThat(product.originRegion()).hasSizeLessThanOrEqualTo(100);
            }
            if (product.harvestYear() != null) {
                assertThat(product.harvestYear()).isBetween(1900, 2100);
            }
            assertThat(product.imageAltTexts()).hasSizeBetween(1, 3);
            product.imageAltTexts().forEach(alt -> assertThat(alt).hasSizeBetween(1, CatalogConstraints.ALT_TEXT_MAX));
            assertThat(product.variants()).as(product.slug()).hasSizeBetween(1, 4);

            List<List<Object>> sizes = new ArrayList<>();
            for (SeedVariant variant : product.variants()) {
                assertThat(variant.sku())
                        .startsWith(SeedCatalog.SKU_PREFIX)
                        .matches(CatalogConstraints.SKU_PATTERN)
                        .hasSizeLessThanOrEqualTo(CatalogConstraints.SKU_MAX);
                assertThat(skus.add(variant.sku()))
                        .as("unique SKU %s", variant.sku())
                        .isTrue();
                assertThat(variant.weightGrams() != null || variant.volumeMl() != null)
                        .isTrue();
                assertThat(variant.price()).isPositive().isLessThanOrEqualTo(PRICE_MAX);
                assertThat(variant.price().scale()).isEqualTo(2);
                if (variant.compareAtPrice() != null) {
                    assertThat(variant.compareAtPrice()).isGreaterThan(variant.price());
                    assertThat(variant.compareAtPrice().scale()).isEqualTo(2);
                }
                assertThat(variant.stock()).isBetween(0, CatalogConstraints.STOCK_MAX);
                assertThat(variant.lowStockThreshold()).isNotNegative();
                sizes.add(Arrays.asList(variant.weightGrams(), variant.volumeMl(), variant.packaging()));
            }
            // product_variants_size_uk: one variant per weight, volume and packaging.
            assertThat(new HashSet<>(sizes)).as(product.slug()).hasSameSizeAs(sizes);
        }
        assertThat(SeedCatalog.PRODUCTS.stream().filter(product -> !product.active()))
                .hasSize(1);
        assertThat(SeedCatalog.PRODUCTS.stream()
                        .filter(product -> product.variants().size() == 1))
                .as("the card's direct add to cart can be tried")
                .hasSize(1);
        assertThat(SeedCatalog.PRODUCTS.stream().map(SeedProduct::name)).contains("Kestane Balı", "Çiçek Balı");
    }
}
