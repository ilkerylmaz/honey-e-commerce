package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.StatementCounter;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;

/** Acceptance criterion 21: a cart of 30 lines costs as many SQL statements as one of a single line. */
@Import(StatementCounter.Config.class)
class CartQueryCountTest extends CartApiTest {

    @Test
    void cartAndPreviewCostTheSameForAnyNumberOfLines() {
        UUID[] variants =
                IntStream.range(0, 30).mapToObj(i -> variant("10.00", 10)).toArray(UUID[]::new);
        String[] items = Arrays.stream(variants).map(id -> item(id, 1)).toArray(String[]::new);

        // variants, shipping settings
        assertThat(StatementCounter.count(() -> ok(preview(items[0])))).isEqualTo(2);
        assertThat(StatementCounter.count(() -> ok(preview(items)))).isEqualTo(2);

        // cart, items, own unpaid order, variants, shipping settings
        ok(add(variants[0], 1));
        assertThat(StatementCounter.count(() -> ok(getCart()))).isEqualTo(5);
        ok(merge(UUID.randomUUID(), Arrays.copyOfRange(items, 1, items.length)));
        assertThat(ok(getCart()).path("lines")).hasSize(30);
        assertThat(StatementCounter.count(() -> ok(getCart()))).isEqualTo(5);
    }

    @Test
    void favoritesCostTheSameForAnyNumber() {
        addFavorite();
        assertThat(StatementCounter.count(this::listFavorites)).isEqualTo(2);
        assertThat(StatementCounter.count(this::favoriteIds)).isEqualTo(1);
        for (int i = 0; i < 20; i++) {
            addFavorite();
        }
        assertThat(StatementCounter.count(this::listFavorites)).isEqualTo(2);
        assertThat(StatementCounter.count(this::favoriteIds)).isEqualTo(1);
    }

    private void favoriteIds() {
        ok(call(HttpMethod.GET, FAVORITES + "/ids", userId, null));
    }

    private void listFavorites() {
        ok(call(HttpMethod.GET, FAVORITES, userId, null));
    }

    private void addFavorite() {
        UUID product = product("10.00", 10).id();
        assertThat(call(HttpMethod.PUT, FAVORITES + "/" + product, userId, null))
                .hasStatus(204);
    }
}
