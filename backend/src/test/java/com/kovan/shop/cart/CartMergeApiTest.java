package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** POST /cart/merge (spec F3 §5.2), acceptance criteria 9 to 11. */
class CartMergeApiTest extends CartApiTest {

    /** Criterion 9. */
    @Test
    void guestCartIsAddedToTheAccountsCart() {
        UUID a = variant("10.00", 50);
        UUID b = variant("10.00", 50);
        UUID c = variant("10.00", 50);
        UUID d = variant("10.00", 50);
        setVariantActive(d, false);
        ok(add(a, 3));
        ok(add(b, 1));

        JsonNode cart = ok(merge(UUID.randomUUID(), item(a, 9), item(c, 2), item(d, 1)));

        assertThat(lines(cart)).containsExactly(line(a, 10), line(b, 1), line(c, 2));
        assertThat(notices(cart)).containsExactly("UNAVAILABLE " + d, "QUANTITY_REDUCED " + a + " 10");
        JsonNode later = ok(getCart());
        assertThat(lines(later)).isEqualTo(lines(cart));
        assertThat(later.path("notices")).isEmpty();
    }

    /** Criterion 10. Another guest cart later is merged again. */
    @Test
    void repeatedMergeChangesNothing() {
        UUID a = variant("10.00", 50);
        UUID mergeId = UUID.randomUUID();
        ok(merge(mergeId, item(a, 2)));

        assertThat(lines(ok(merge(mergeId, item(a, 2))))).containsExactly(line(a, 2));
        assertThat(lines(ok(merge(UUID.randomUUID(), item(a, 2))))).containsExactly(line(a, 4));
    }

    /** Criterion 11. */
    @Test
    void guestLinesBeyondTheLimitAreDropped() {
        for (int i = 0; i < 29; i++) {
            ok(add(variant("10.00", 10), 1));
        }
        UUID first = variant("10.00", 10);
        UUID second = variant("10.00", 10);
        UUID third = variant("10.00", 10);

        JsonNode cart = ok(merge(UUID.randomUUID(), item(first, 1), item(second, 1), item(third, 1)));

        assertThat(cart.path("lines")).hasSize(30);
        assertThat(lines(cart).getLast()).isEqualTo(line(first, 1));
        assertThat(notices(cart)).containsExactly("LINE_LIMIT " + second, "LINE_LIMIT " + third);
    }

    /** PLAN §8.1: min(guest + stored, stock, 10). */
    @Test
    void sumIsCutToTheStock() {
        UUID honey = variant("10.00", 5);
        ok(add(honey, 3));

        JsonNode cart = ok(merge(UUID.randomUUID(), item(honey, 9)));

        assertThat(lines(cart)).containsExactly(line(honey, 5));
        assertThat(notices(cart)).containsExactly("QUANTITY_REDUCED " + honey + " 5");
        assertThat(amount(cart, "subtotal")).isEqualTo("50.00");
        assertThat(notices(ok(getCart()))).isEmpty();
    }

    @Test
    void variantOutOfStockInBothCartsStaysWithoutCounting() {
        UUID soldOut = variant("10.00", 50);
        UUID honey = variant("20.00", 50);
        ok(add(soldOut, 8));
        setStock(soldOut, 0);

        JsonNode cart = ok(merge(UUID.randomUUID(), item(soldOut, 5), item(honey, 1)));

        assertThat(lines(cart)).containsExactly(line(soldOut, 10), line(honey, 1));
        assertThat(notices(cart)).containsExactly("QUANTITY_REDUCED " + soldOut + " 10", "OUT_OF_STOCK " + soldOut);
        assertThat(cart.path("summary").path("itemCount").asInt()).isEqualTo(1);
        assertThat(amount(cart, "subtotal")).isEqualTo("20.00");
    }

    @Test
    void variantNotOnSaleInBothCartsIsReportedOnce() {
        UUID retired = variant("10.00", 50);
        UUID honey = variant("10.00", 50);
        ok(add(retired, 2));
        ok(add(honey, 1));
        setVariantActive(retired, false);

        JsonNode cart = ok(merge(UUID.randomUUID(), item(retired, 3)));

        assertThat(lines(cart)).containsExactly(line(honey, 1));
        assertThat(notices(cart)).containsExactly("UNAVAILABLE " + retired);
        assertThat(notices(ok(getCart()))).isEmpty();
    }

    @Test
    void fullCartTakesMoreOfItsOwnVariantsOnly() {
        List<UUID> stored = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            stored.add(variant("10.00", 10));
            ok(add(stored.getLast(), 1));
        }
        UUID oneMore = variant("10.00", 10);

        JsonNode cart = ok(merge(UUID.randomUUID(), item(oneMore, 1), item(stored.getLast(), 2)));

        assertThat(cart.path("lines")).hasSize(30);
        assertThat(lines(cart).getLast()).isEqualTo(line(stored.getLast(), 3));
        assertThat(notices(cart)).containsExactly("LINE_LIMIT " + oneMore);
    }

    /** The first cart of an account: one request stores many lines and keeps their order. Sold out ones come along. */
    @Test
    void mergeCreatesTheCartInTheGuestsOrder() {
        List<String> items = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            UUID variant = variant("10.00", i == 5 ? 0 : 10);
            items.add(item(variant, 1 + i % 3));
            expected.add(line(variant, 1 + i % 3));
        }

        JsonNode cart = ok(merge(UUID.randomUUID(), items.toArray(String[]::new)));

        assertThat(lines(cart)).isEqualTo(expected);
        assertThat(notices(cart)).singleElement().asString().startsWith("OUT_OF_STOCK ");
        assertThat(lines(ok(getCart()))).isEqualTo(expected);
    }
}
