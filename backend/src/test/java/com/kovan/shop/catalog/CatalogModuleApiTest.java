package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** {@link CatalogApi}, what the catalog offers to the cart and to ordering (spec F3 §8). */
@Import(StatementCounter.Config.class)
class CatalogModuleApiTest extends CatalogApiTest {

    @Autowired
    private CatalogApi catalog;

    @Test
    void variantSnapshotHasTheProductAndTheStock() {
        CategoryRow category = fixtures.category();
        ProductRow product = fixtures.product(category.id())
                .name("Kestane Balı")
                .origin("Karadeniz")
                .images(2)
                .variant(new Variant(460, null, "GLASS", "349.90", "399.90", 3, 5, true, 0))
                .variant(new Variant(null, 20, null, "90.00", null, 6, 5, true, 1))
                .create();

        VariantSnapshot jar = snapshot(product.variantIds().get(0));
        assertThat(jar.variantId()).isEqualTo(product.variantIds().get(0));
        assertThat(jar.productId()).isEqualTo(product.id());
        assertThat(jar.productSlug()).isEqualTo(product.slug());
        assertThat(jar.productName()).isEqualTo("Kestane Balı");
        assertThat(jar.coverImage().altText()).isEqualTo("Görsel 0");
        assertThat(jar.coverImage().url()).contains("products/" + product.id());
        assertThat(jar.weightGrams()).isEqualTo(460);
        assertThat(jar.volumeMl()).isNull();
        assertThat(jar.packaging()).isEqualTo(Packaging.GLASS);
        assertThat(jar.originRegion()).isEqualTo("Karadeniz");
        assertThat(jar.price()).isEqualTo(new BigDecimal("349.90"));
        assertThat(jar.stockQuantity()).isEqualTo(3);
        assertThat(jar.stockStatus()).isEqualTo(StockStatus.LOW_STOCK);
        assertThat(jar.sellable()).isTrue();

        VariantSnapshot drops = snapshot(product.variantIds().get(1));
        assertThat(drops.weightGrams()).isNull();
        assertThat(drops.volumeMl()).isEqualTo(20);
        assertThat(drops.packaging()).isNull();
        assertThat(drops.stockStatus()).isEqualTo(StockStatus.IN_STOCK);
    }

    /** Spec F3 §5.1 rule 1: variant, product and category must all be active. The stock does not matter. */
    @Test
    void variantsThatCannotBeBoughtAreReportedAsNotSellable() {
        CategoryRow active = fixtures.category();
        CategoryRow inactive = fixtures.category(false, 0, "Kapalı");
        ProductRow mixed = fixtures.product(active.id())
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 10, 5, false, 1))
                .create();
        ProductRow inactiveProduct = fixtures.product(active.id())
                .active(false)
                .variant(250, null, "10.00")
                .create();
        ProductRow inInactiveCategory =
                fixtures.product(inactive.id()).variant(250, null, "10.00").create();

        VariantSnapshot soldOut = snapshot(mixed.variantIds().get(0));
        assertThat(soldOut.sellable()).isTrue();
        assertThat(soldOut.stockStatus()).isEqualTo(StockStatus.OUT_OF_STOCK);
        assertThat(soldOut.coverImage()).isNull();
        assertThat(snapshot(mixed.variantIds().get(1)).sellable()).isFalse();
        assertThat(snapshot(inactiveProduct.variantIds().getFirst()).sellable()).isFalse();
        assertThat(snapshot(inInactiveCategory.variantIds().getFirst()).sellable())
                .isFalse();

        assertThat(catalog.isSellableProduct(mixed.id())).isTrue();
        assertThat(catalog.isSellableProduct(inactiveProduct.id())).isFalse();
        assertThat(catalog.isSellableProduct(inInactiveCategory.id())).isFalse();
        assertThat(catalog.isSellableProduct(UUID.randomUUID())).isFalse();
        assertThat(catalog.productCards(List.of(mixed.id(), inactiveProduct.id(), inInactiveCategory.id())))
                .extracting(ProductCard::id)
                .containsExactly(mixed.id());
    }

    @Test
    void productCardHasTheFactsOfTheStorefrontList() {
        CategoryRow category = fixtures.category();
        ProductRow single = fixtures.product(category.id())
                .name("Çam Balı")
                .texts("Kısa", "Uzun")
                .featured(true)
                .images(1)
                .variant(new Variant(250, null, null, "120.00", "150.00", 10, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 10, 5, false, 1))
                .create();
        ProductRow several = fixtures.product(category.id())
                .variant(250, null, "10.00")
                .variant(500, null, "18.00")
                .create();

        ProductCard card = catalog.productCards(List.of(single.id())).getFirst();
        assertThat(card.slug()).isEqualTo(single.slug());
        assertThat(card.name()).isEqualTo("Çam Balı");
        assertThat(card.shortDescription()).isEqualTo("Kısa");
        assertThat(card.productType()).isEqualTo(ProductType.HONEY);
        assertThat(card.categorySlug()).isEqualTo(category.slug());
        assertThat(card.categoryName()).isEqualTo("Kategori");
        assertThat(card.coverImage().altText()).isEqualTo("Görsel 0");
        assertThat(card.priceFrom()).isEqualTo(new BigDecimal("120.00"));
        assertThat(card.compareAtPriceFrom()).isEqualTo(new BigDecimal("150.00"));
        assertThat(card.hasMultipleVariants()).isFalse();
        assertThat(card.singleVariantId()).isEqualTo(single.variantIds().getFirst());
        assertThat(card.stockStatus()).isEqualTo(StockStatus.IN_STOCK);
        assertThat(card.featured()).isTrue();

        ProductCard other = catalog.productCards(List.of(several.id())).getFirst();
        assertThat(other.hasMultipleVariants()).isTrue();
        assertThat(other.singleVariantId()).isNull();
        assertThat(other.coverImage()).isNull();
    }

    @Test
    void unknownAndRepeatedIdsAreHandled() {
        ProductRow product = fixtures.product(fixtures.category().id())
                .variant(250, null, "10.00")
                .create();
        UUID variantId = product.variantIds().getFirst();

        assertThat(catalog.variants(List.of(variantId, variantId, UUID.randomUUID())))
                .extracting(VariantSnapshot::variantId)
                .containsExactly(variantId);
        assertThat(catalog.productCards(List.of(product.id(), product.id(), UUID.randomUUID())))
                .extracting(ProductCard::id)
                .containsExactly(product.id());
    }

    @Test
    void anyNumberOfIdsCostsOneStatementAndNoneCostsNothing() {
        CategoryRow category = fixtures.category();
        List<UUID> productIds = new ArrayList<>();
        List<UUID> variantIds = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            ProductRow product = fixtures.product(category.id())
                    .images(1)
                    .variant(250, null, "10.00")
                    .create();
            productIds.add(product.id());
            variantIds.addAll(product.variantIds());
        }

        assertThat(StatementCounter.count(
                        () -> assertThat(catalog.variants(variantIds)).hasSize(30)))
                .isEqualTo(1);
        assertThat(StatementCounter.count(
                        () -> assertThat(catalog.productCards(productIds)).hasSize(30)))
                .isEqualTo(1);
        assertThat(StatementCounter.count(() -> {
                    assertThat(catalog.variants(List.of())).isEmpty();
                    assertThat(catalog.productCards(List.of())).isEmpty();
                }))
                .isZero();
    }

    private VariantSnapshot snapshot(UUID variantId) {
        List<VariantSnapshot> snapshots = catalog.variants(List.of(variantId));
        assertThat(snapshots).hasSize(1);
        return snapshots.getFirst();
    }
}
