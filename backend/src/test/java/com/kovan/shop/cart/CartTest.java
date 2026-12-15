package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** The cart endpoints (spec F3 §5, §5.1, §5.3), acceptance criteria 2 to 8 and 13 to 16. Merging: CartMergeApiTest. */
class CartTest extends CartApiTest {

    @Autowired
    private ShippingApi shipping;

    @Autowired
    private TransactionTemplate transaction;

    // --- guest preview ---

    /** Criteria 2 and 16. */
    @Test
    void previewShowsCurrentFactsAndTotals() {
        ProductRow honey = fixtures.product(category.id())
                .name("Kestane Balı")
                .origin("Karadeniz")
                .images(1)
                .variant(new Variant(460, null, "GLASS", "349.90", "399.90", 4, 5, true, 0))
                .create();
        UUID jar = honey.variantIds().getFirst();
        UUID pollen = variant("20.00", 100);

        MvcTestResult result = preview(item(jar, 2), item(pollen, 1));

        JsonNode cart = ok(result);
        assertThat(lines(cart)).containsExactly(line(jar, 2), line(pollen, 1));
        JsonNode first = cart.path("lines").get(0);
        assertThat(first.propertyNames())
                .containsExactlyInAnyOrder(
                        "variantId",
                        "productId",
                        "productSlug",
                        "productName",
                        "coverImage",
                        "weightGrams",
                        "volumeMl",
                        "packaging",
                        "originRegion",
                        "unitPrice",
                        "quantity",
                        "lineTotal",
                        "stockStatus");
        assertThat(first.path("productId").asString()).isEqualTo(honey.id().toString());
        assertThat(first.path("productSlug").asString()).isEqualTo(honey.slug());
        assertThat(first.path("productName").asString()).isEqualTo("Kestane Balı");
        assertThat(first.path("coverImage").path("url").asString()).isNotBlank();
        assertThat(first.path("weightGrams").asInt()).isEqualTo(460);
        assertThat(first.path("volumeMl").isNull()).isTrue();
        assertThat(first.path("packaging").asString()).isEqualTo("GLASS");
        assertThat(first.path("originRegion").asString()).isEqualTo("Karadeniz");
        assertThat(first.path("unitPrice").asString()).isEqualTo("349.90");
        assertThat(first.path("lineTotal").asString()).isEqualTo("699.80");
        assertThat(first.path("stockStatus").asString()).isEqualTo("LOW_STOCK");
        assertThat(cart.path("notices")).isEmpty();
        assertThat(cart.path("summary").path("itemCount").asInt()).isEqualTo(3);
        assertThat(amount(cart, "subtotal")).isEqualTo("719.80");
        assertThat(amount(cart, "shippingFee")).isEqualTo("49.00");
        assertThat(amount(cart, "total")).isEqualTo("768.80");
        assertThat(amount(cart, "freeShippingThreshold")).isEqualTo("750.00");
        assertThat(amount(cart, "freeShippingRemaining")).isEqualTo("30.20");
    }

    /** Criterion 5: the client keeps the corrected lines, so the second preview has nothing to report. */
    @Test
    void previewCutsToTheStockOnce() {
        UUID few = variant("10.00", 3);

        JsonNode first = ok(preview(item(few, 5)));
        assertThat(lines(first)).containsExactly(line(few, 3));
        assertThat(notices(first)).containsExactly("QUANTITY_REDUCED " + few + " 3");

        assertThat(notices(ok(preview(item(few, 3))))).isEmpty();
    }

    @Test
    void previewDropsWhatIsNotOnSale() {
        ProductRow retired = fixtures.product(category.id())
                .name("Eski Bal")
                .variant(250, null, "10.00")
                .create();
        setProductActive(retired.id(), false);
        UUID retiredVariant = retired.variantIds().getFirst();
        UUID unknown = UUID.randomUUID();

        JsonNode cart = ok(preview(item(retiredVariant, 1), item(unknown, 1)));

        assertThat(cart.path("lines")).isEmpty();
        assertThat(notices(cart)).containsExactly("UNAVAILABLE " + retiredVariant, "UNAVAILABLE " + unknown);
        assertThat(cart.path("notices").get(0).path("productName").asString()).isEqualTo("Eski Bal");
        assertThat(cart.path("notices").get(1).path("productName").isNull()).isTrue();
    }

    /** Criterion 13. */
    @Test
    void shippingIsFreeFromTheThresholdAndForAnEmptyCart() {
        JsonNode below = ok(preview(item(variant("749.99", 10), 1)));
        assertThat(amount(below, "shippingFee")).isEqualTo("49.00");
        assertThat(amount(below, "freeShippingRemaining")).isEqualTo("0.01");

        JsonNode reached = ok(preview(item(variant("750.00", 10), 1)));
        assertThat(amount(reached, "shippingFee")).isEqualTo("0.00");
        assertThat(amount(reached, "freeShippingRemaining")).isEqualTo("0.00");
        assertThat(amount(reached, "total")).isEqualTo("750.00");

        JsonNode empty = ok(preview());
        assertThat(amount(empty, "shippingFee")).isEqualTo("0.00");
        assertThat(amount(empty, "total")).isEqualTo("0.00");
    }

    /** The settings are read for every quote: a change applies at once. */
    @Test
    void shippingFollowsTheStoreSettings() {
        transaction.executeWithoutResult(status -> {
            jdbc.sql("UPDATE shop.store_settings SET value = '\"59.90\"' WHERE key = 'shipping.flat_fee'")
                    .update();
            jdbc.sql("UPDATE shop.store_settings SET value = '\"500\"' WHERE key = 'shipping.free_threshold'")
                    .update();
            assertThat(shipping.quote(new BigDecimal("499.00")))
                    .isEqualTo(new ShippingQuote(
                            new BigDecimal("59.90"), new BigDecimal("500.00"), new BigDecimal("1.00")));
            status.setRollbackOnly();
        });
    }

    /** Criterion 15. A stale token does not turn the public endpoint into a 401. */
    @Test
    void previewIsPublicAndLimitedPerAddress() {
        String body = "{\"items\":[]}";
        assertThat(mvc.post()
                        .uri(PREVIEW)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer broken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .hasStatusOk();
        for (int i = 0; i < 119; i++) {
            assertThat(call(HttpMethod.POST, PREVIEW, null, body)).hasStatusOk();
        }

        MvcTestResult limited = call(HttpMethod.POST, PREVIEW, null, body);

        assertProblem(limited, 429, "RATE_LIMITED");
        assertThat(limited).containsHeader(HttpHeaders.RETRY_AFTER);
    }

    // --- stored cart ---

    @Test
    void customerWithoutACartHasAnEmptyOne() {
        JsonNode cart = ok(getCart());

        assertThat(cart.path("lines")).isEmpty();
        assertThat(amount(cart, "total")).isEqualTo("0.00");
        assertThat(ok(remove(UUID.randomUUID())).path("lines")).isEmpty();
        assertThat(count("carts", userId)).isZero();
    }

    @Test
    void linesKeepTheOrderInWhichTheyWereAdded() {
        List<UUID> variants =
                IntStream.range(0, 5).mapToObj(i -> variant("10.00", 10)).toList();
        variants.forEach(variant -> ok(add(variant, 1)));

        JsonNode again = ok(add(variants.getFirst(), 2));

        assertThat(lines(again))
                .containsExactly(
                        line(variants.get(0), 3),
                        line(variants.get(1), 1),
                        line(variants.get(2), 1),
                        line(variants.get(3), 1),
                        line(variants.get(4), 1));
        assertThat(lines(ok(getCart()))).isEqualTo(lines(again));
    }

    /** Criterion 4. */
    @Test
    void additionsStopAtTheLimitPerLine() {
        UUID honey = variant("10.00", 50);
        assertThat(notices(ok(add(honey, 8)))).isEmpty();

        JsonNode cart = ok(add(honey, 5));

        assertThat(lines(cart)).containsExactly(line(honey, 10));
        assertThat(notices(cart)).containsExactly("QUANTITY_REDUCED " + honey + " 10");
        assertThat(notices(ok(getCart()))).isEmpty();
    }

    /** Criterion 3: no price is stored, so a new one simply shows. */
    @Test
    void changedPriceShowsWithoutNotice() {
        UUID honey = variant("100.00", 50);
        ok(add(honey, 2));
        jdbc.sql("UPDATE shop.product_variants SET price = 110.50 WHERE id = :id")
                .param("id", honey)
                .update();

        JsonNode cart = ok(getCart());

        assertThat(cart.path("lines").get(0).path("unitPrice").asString()).isEqualTo("110.50");
        assertThat(amount(cart, "subtotal")).isEqualTo("221.00");
        assertThat(cart.path("notices")).isEmpty();
    }

    /** Criterion 6. */
    @Test
    void lineOutOfStockWaitsForStock() {
        UUID honey = variant("100.00", 50);
        ok(add(honey, 5));
        setStock(honey, 0);

        for (int i = 0; i < 2; i++) {
            JsonNode soldOut = ok(getCart());
            assertThat(lines(soldOut)).containsExactly(line(honey, 5));
            assertThat(notices(soldOut)).containsExactly("OUT_OF_STOCK " + honey);
            JsonNode line = soldOut.path("lines").get(0);
            assertThat(line.path("lineTotal").asString()).isEqualTo("0.00");
            assertThat(line.path("stockStatus").asString()).isEqualTo("OUT_OF_STOCK");
            assertThat(soldOut.path("summary").path("itemCount").asInt()).isZero();
            assertThat(amount(soldOut, "total")).isEqualTo("0.00");
        }

        setStock(honey, 4);
        JsonNode back = ok(getCart());
        assertThat(lines(back)).containsExactly(line(honey, 4));
        assertThat(notices(back)).containsExactly("QUANTITY_REDUCED " + honey + " 4");
        assertThat(amount(back, "subtotal")).isEqualTo("400.00");
    }

    /** Criterion 7, for the variant, its product and its category. */
    @Test
    void lineNotOnSaleIsRemovedAndReportedOnce() {
        UUID ofVariant = variant("10.00", 10);
        ProductRow product = product("10.00", 10);
        UUID ofProduct = product.variantIds().getFirst();
        CategoryRow otherCategory = fixtures.category();
        UUID ofCategory = fixtures.product(otherCategory.id())
                .variant(250, null, "10.00")
                .create()
                .variantIds()
                .getFirst();
        UUID staying = variant("10.00", 10);
        for (UUID variant : List.of(ofVariant, ofProduct, ofCategory, staying)) {
            ok(add(variant, 1));
        }
        setVariantActive(ofVariant, false);
        setProductActive(product.id(), false);
        fixtures.setCategoryActive(otherCategory.id(), false);

        JsonNode cart = ok(getCart());

        assertThat(lines(cart)).containsExactly(line(staying, 1));
        assertThat(notices(cart))
                .containsExactly("UNAVAILABLE " + ofVariant, "UNAVAILABLE " + ofProduct, "UNAVAILABLE " + ofCategory);
        assertThat(notices(ok(getCart()))).isEmpty();
        setVariantActive(ofVariant, true);
        assertThat(lines(ok(getCart()))).containsExactly(line(staying, 1));
    }

    /** Criterion 14; nothing changes, and a correction that was due is still reported afterwards. */
    @Test
    void refusedAdditionsChangeNothing() {
        UUID inCart = variant("10.00", 10);
        ok(add(inCart, 5));
        setStock(inCart, 3);
        UUID soldOut = variant("10.00", 0);
        UUID retired = variant("10.00", 10);
        setVariantActive(retired, false);

        assertProblem(add(soldOut, 1), 409, "CART_ITEM_OUT_OF_STOCK");
        assertProblem(add(retired, 1), 409, "CART_ITEM_UNAVAILABLE");
        assertProblem(add(UUID.randomUUID(), 1), 409, "CART_ITEM_UNAVAILABLE");

        JsonNode cart = ok(getCart());
        assertThat(lines(cart)).containsExactly(line(inCart, 3));
        assertThat(notices(cart)).containsExactly("QUANTITY_REDUCED " + inCart + " 3");
    }

    /** Criterion 8. A line that is not on sale any more makes room. */
    @Test
    void cartTakesThirtyDifferentVariants() {
        List<UUID> variants = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            variants.add(variant("10.00", 10));
            ok(add(variants.getLast(), 1));
        }
        UUID oneMore = variant("10.00", 10);

        assertProblem(add(oneMore, 1), 409, "CART_LINE_LIMIT_REACHED");
        assertThat(ok(getCart()).path("lines")).hasSize(30);
        assertThat(lines(ok(add(variants.getFirst(), 1)))).contains(line(variants.getFirst(), 2));

        setVariantActive(variants.get(1), false);
        JsonNode cart = ok(add(oneMore, 1));
        assertThat(cart.path("lines")).hasSize(30);
        assertThat(notices(cart)).containsExactly("UNAVAILABLE " + variants.get(1));
    }

    @Test
    void quantityCanBeSetAndLinesRemoved() {
        UUID honey = variant("10.00", 4);
        UUID pollen = variant("20.00", 10);
        ok(add(honey, 1));
        ok(add(pollen, 2));

        assertThat(lines(ok(update(honey, 3)))).containsExactly(line(honey, 3), line(pollen, 2));
        JsonNode cut = ok(update(honey, 9));
        assertThat(lines(cut)).containsExactly(line(honey, 4), line(pollen, 2));
        assertThat(notices(cut)).containsExactly("QUANTITY_REDUCED " + honey + " 4");

        assertThat(lines(ok(remove(honey)))).containsExactly(line(pollen, 2));
        assertThat(lines(ok(remove(honey)))).containsExactly(line(pollen, 2));
        assertProblem(update(honey, 1), 404, "RESOURCE_NOT_FOUND");
    }

    /** Criterion 15: everyone has a cart of their own. */
    @Test
    void cartsOfDifferentUsersAreSeparate() {
        UUID honey = variant("10.00", 10);
        ok(add(honey, 2));
        UUID other = customer();

        assertThat(ok(call(HttpMethod.GET, CART, other, null)).path("lines")).isEmpty();
        assertProblem(call(HttpMethod.PUT, ITEMS + "/" + honey, other, "{\"quantity\":1}"), 404, "RESOURCE_NOT_FOUND");
        ok(call(HttpMethod.DELETE, ITEMS + "/" + honey, other, null));
        assertThat(lines(ok(getCart()))).containsExactly(line(honey, 2));
    }

    @Test
    void storedCartNeedsALogin() {
        UUID id = UUID.randomUUID();
        String merge = "{\"mergeId\":\"" + id + "\",\"items\":[]}";
        assertProblem(call(HttpMethod.GET, CART, null, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.POST, ITEMS, null, item(id, 1)), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.PUT, ITEMS + "/" + id, null, "{\"quantity\":1}"), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.DELETE, ITEMS + "/" + id, null, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.POST, MERGE, null, merge), 401, "AUTH_UNAUTHENTICATED");
    }

    // --- validation (criterion 14, §5.3) ---

    @Test
    void invalidQuantitiesAreRejected() {
        UUID id = UUID.randomUUID();

        assertFieldErrors(add(id, 0), tuple("quantity", "Min"));
        assertFieldErrors(add(id, 11), tuple("quantity", "Max"));
        assertFieldErrors(
                call(HttpMethod.POST, ITEMS, userId, "{}"),
                tuple("variantId", "NotNull"),
                tuple("quantity", "NotNull"));
        assertFieldErrors(update(id, 0), tuple("quantity", "Min"));
        assertFieldErrors(update(id, 11), tuple("quantity", "Max"));
        assertThat(count("carts", userId)).isZero();
    }

    @Test
    void invalidListsOfItemsAreRejected() {
        UUID id = UUID.randomUUID();
        String[] tooMany =
                IntStream.range(0, 31).mapToObj(i -> item(UUID.randomUUID(), 1)).toArray(String[]::new);

        assertFieldErrors(preview(item(id, 1), item(id, 2)), tuple("items[1].variantId", "CART_DUPLICATE_VARIANT"));
        assertFieldErrors(preview(item(id, 0)), tuple("items[0].quantity", "Min"));
        assertFieldErrors(preview(item(id, 1), item(UUID.randomUUID(), 11)), tuple("items[1].quantity", "Max"));
        assertFieldErrors(preview("null"), tuple("items[0]", "NotNull"));
        assertFieldErrors(preview(tooMany), tuple("items", "Size"));
        assertFieldErrors(call(HttpMethod.POST, PREVIEW, null, "{}"), tuple("items", "NotNull"));
        assertFieldErrors(merge(id, tooMany), tuple("items", "Size"));
        assertFieldErrors(merge(id, item(id, 1), item(id, 1)), tuple("items[1].variantId", "CART_DUPLICATE_VARIANT"));
        assertFieldErrors(call(HttpMethod.POST, MERGE, userId, "{\"items\":[]}"), tuple("mergeId", "NotNull"));
        assertThat(count("carts", userId)).isZero();
    }
}
