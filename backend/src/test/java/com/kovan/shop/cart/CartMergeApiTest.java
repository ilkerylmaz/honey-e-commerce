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
