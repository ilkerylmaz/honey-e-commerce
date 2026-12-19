package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import com.kovan.shop.common.domain.DomainException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionTemplate;

/** {@link CatalogApi}, what the catalog offers to the cart and to ordering (spec F3 §8, F4 §8). */
@Import(StatementCounter.Config.class)
class CatalogModuleApiTest extends CatalogApiTest {

    @Autowired
    private CatalogApi catalog;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void variantSnapshotHasTheProductAndTheStock() {
        CategoryRow category = fixtures.category();
        ProductRow product = fixtures.product(category.id())
                .name("Kestane Balı")
                .type("PROPOLIS")
                .origin("Karadeniz")
                .images(2)
                .variant(new Variant(460, null, "GLASS", "349.90", "399.90", 3, 5, true, 0))
                .variant(new Variant(null, 20, null, "90.00", null, 6, 5, true, 1))
                .create();

        VariantSnapshot jar = snapshot(product.variantIds().get(0));
        assertThat(jar.variantId()).isEqualTo(product.variantIds().get(0));
        assertThat(jar.productId()).isEqualTo(product.id());
        assertThat(jar.sku()).isEqualTo(column(jar.variantId(), "sku", String.class));
        assertThat(jar.productType()).isEqualTo(ProductType.PROPOLIS);
        assertThat(jar.taxRate()).isEqualTo(1);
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
        assertThat(jar.lowStockThreshold()).isEqualTo(5);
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
    void variantsAreFoundBySku() {
        ProductRow product = fixtures.product(fixtures.category().id())
                .variant(250, null, "10.00")
                .create();
        VariantSnapshot variant = catalog.variants(product.variantIds()).getFirst();

        assertThat(catalog.variantsBySku(List.of(variant.sku(), "NO-SUCH-SKU"))).containsExactly(variant);
        assertThat(catalog.variantsBySku(List.of())).isEmpty();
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

    @Test
    void plusStockChangesTheStockAndItsStatusOnly() {
        VariantSnapshot soldOut = snapshot(variant(0));

        VariantSnapshot few = soldOut.plusStock(5);
        assertThat(few.stockQuantity()).isEqualTo(5);
        assertThat(few.stockStatus()).isEqualTo(StockStatus.LOW_STOCK);
        assertThat(few)
                .usingRecursiveComparison()
                .ignoringFields("stockQuantity", "stockStatus")
                .isEqualTo(soldOut);
        assertThat(few.plusStock(1).stockStatus()).isEqualTo(StockStatus.IN_STOCK);
        assertThat(soldOut.plusStock(0)).isEqualTo(soldOut);
        assertThatIllegalArgumentException().isThrownBy(() -> soldOut.plusStock(-1));
    }

    // --- stock changes (spec F4 §5.1 step 7) ---

    @Test
    void changeStockTakesAndGivesBack() {
        UUID taken = variant(5);
        UUID givenBack = variant(0);
        UUID untouched = variant(7);
        clock.freeze();
        clock.advance(Duration.ofMinutes(5));

        changeStock(Map.of(taken, -5, givenBack, 3, untouched, 0));

        assertThat(stock(taken)).isZero();
        assertThat(stock(givenBack)).isEqualTo(3);
        assertThat(stock(untouched)).isEqualTo(7);
        assertThat(column(taken, "version", Long.class)).isEqualTo(1);
        assertThat(column(givenBack, "version", Long.class)).isEqualTo(1);
        assertThat(column(untouched, "version", Long.class)).isZero();
        assertThat(column(taken, "updated_at", OffsetDateTime.class).toInstant())
                .isEqualTo(clock.instant().truncatedTo(ChronoUnit.MICROS));
    }

    /** Whichever of the variants fails, the changes before it are undone too. */
    @Test
    void changeStockDoesAllOrNothing() {
        for (int round = 0; round < 4; round++) {
            UUID plenty = variant(10);
            UUID few = variant(2);

            assertOutOfStock(() -> changeStock(Map.of(plenty, -3, few, -3)));

            assertThat(stock(plenty)).isEqualTo(10);
            assertThat(stock(few)).isEqualTo(2);
        }
        assertOutOfStock(() -> changeStock(Map.of(UUID.randomUUID(), -1)));
    }

    /** A caller that swallows the error must not commit half of the changes. */
    @Test
    void failedChangeStockMarksTheTransactionForRollback() {
        UUID few = variant(2);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    catalog.changeStock(Map.of(few, -1));
                    assertOutOfStock(() -> catalog.changeStock(Map.of(few, -2)));
                }))
                .isInstanceOf(UnexpectedRollbackException.class);

        assertThat(stock(few)).isEqualTo(2);
    }

    @Test
    void changeStockNeedsTheTransactionOfTheCaller() {
        UUID variant = variant(5);

        assertThatThrownBy(() -> catalog.changeStock(Map.of(variant, -1)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(stock(variant)).isEqualTo(5);
    }

    /** An admin who saw the stock before the order must not overwrite what the order took. */
    @Test
    void adminEditFromBeforeAnOrderIsRefused() {
        UUID variant = variant(5);
        changeStock(Map.of(variant, -2));

        assertProblem(adminPut("/variants/" + variant + "/stock", """
                        {"quantity":5,"version":0}"""), 409, "CONCURRENT_MODIFICATION");

        assertThat(stock(variant)).isEqualTo(3);
        assertThat(adminPut("/variants/" + variant + "/stock", """
                        {"quantity":9,"version":1}""")).hasStatusOk();
    }

    private void changeStock(Map<UUID, Integer> changes) {
        transaction.executeWithoutResult(status -> catalog.changeStock(changes));
    }

    private static void assertOutOfStock(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(DomainException.class, ex -> {
            assertThat(ex.code()).isEqualTo("CART_ITEM_OUT_OF_STOCK");
            assertThat(ex.status().value()).isEqualTo(409);
        });
    }

    private UUID variant(int stock) {
        return fixtures.product(fixtures.category().id())
                .variant(new Variant(250, null, null, "10.00", null, stock, 5, true, 0))
                .create()
                .variantIds()
                .getFirst();
    }

    private int stock(UUID variantId) {
        return column(variantId, "stock_quantity", Integer.class);
    }

    private <T> T column(UUID variantId, String name, Class<T> type) {
        return jdbc.sql("SELECT " + name + " FROM shop.product_variants WHERE id = :id")
                .param("id", variantId)
                .query((rs, row) -> rs.getObject(1, type))
                .single();
    }

    private VariantSnapshot snapshot(UUID variantId) {
        List<VariantSnapshot> snapshots = catalog.variants(List.of(variantId));
        assertThat(snapshots).hasSize(1);
        return snapshots.getFirst();
    }
}
