package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** The favorites endpoints (spec F3 §3, §5), acceptance criteria 15, 17 and 19. The limit: CartConcurrencyTest. */
class FavoriteTest extends CartApiTest {

    /** Criterion 17. */
    @Test
    void favoritesAreListedNewestFirst() {
        UUID first = product("10.00", 10).id();
        UUID second = product("10.00", 10).id();

        assertThat(addFavorite(first)).hasStatus(204);
        assertThat(addFavorite(second)).hasStatus(204);
        assertThat(addFavorite(first)).hasStatus(204);

        assertThat(listed("")).containsExactly(second.toString(), first.toString());
        assertThat(ids()).containsExactly(second.toString(), first.toString());

        assertThat(removeFavorite(second)).hasStatus(204);
        assertThat(removeFavorite(second)).hasStatus(204);
        assertThat(listed("")).containsExactly(first.toString());
    }

    /** One product card shows both (spec F3 §12): the two responses must not drift apart. */
    @Test
    void favoriteIsTheSameJsonAsAProductOfTheList() {
        ProductRow full = fixtures.product(category.id())
                .name("Çam Balı")
                .texts("Kısa", "Uzun")
                .featured(true)
                .images(2)
                .variant(new Variant(250, null, "GLASS", "120.00", "150.00", 10, 5, true, 0))
                .create();
        ProductRow plain = fixtures.product(category.id())
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 0, 5, true, 1))
                .create();
        assertThat(addFavorite(full.id())).hasStatus(204);
        assertThat(addFavorite(plain.id())).hasStatus(204);

        JsonNode favorites = ok(call(HttpMethod.GET, FAVORITES, userId, null)).path("content");
        JsonNode products = ok(call(HttpMethod.GET, "/api/v1/products?category=" + category.slug(), null, null))
                .path("content");

        assertThat(favorites).hasSize(2);
        assertThat(favorites.valueStream()).containsExactlyInAnyOrderElementsOf(products);
    }

    /** Criterion 19. */
    @Test
    void favoriteNotOnSaleIsHiddenButKept() {
        UUID product = product("10.00", 10).id();
        UUID other = product("10.00", 10).id();
        addFavorite(product);
        addFavorite(other);
        setProductActive(product, false);

        JsonNode page = ok(call(HttpMethod.GET, FAVORITES, userId, null));
        assertThat(page.path("content")).hasSize(1);
        assertThat(page.path("page").path("totalElements").asInt()).isEqualTo(1);
        assertThat(ids()).contains(product.toString());
        // Adding it again is still fine: it is a favorite.
        assertThat(addFavorite(product)).hasStatus(204);

        setProductActive(product, true);
        assertThat(listed("")).containsExactly(other.toString(), product.toString());
    }

    @Test
    void favoritesArePaged() {
        List<String> newestFirst = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID product = product("10.00", 10).id();
            addFavorite(product);
            newestFirst.addFirst(product.toString());
        }

        assertThat(listed("?size=2")).isEqualTo(newestFirst.subList(0, 2));
        assertThat(listed("?size=2&page=2")).isEqualTo(newestFirst.subList(4, 5));
        assertThat(listed("?size=2&page=3")).isEmpty();
        JsonNode page = ok(call(HttpMethod.GET, FAVORITES, userId, null)).path("page");
        assertThat(page.path("size").asInt()).isEqualTo(24);
        assertThat(page.path("totalElements").asInt()).isEqualTo(5);
        assertFieldErrors(call(HttpMethod.GET, FAVORITES + "?size=49", userId, null), tuple("size", "Max"));
        assertFieldErrors(call(HttpMethod.GET, FAVORITES + "?page=-1", userId, null), tuple("page", "Min"));
    }

    @Test
    void onlyProductsOnSaleCanBeAdded() {
        UUID retired = product("10.00", 10).id();
        setProductActive(retired, false);
        UUID soldOut = product("10.00", 0).id();

        assertProblem(addFavorite(retired), 404, "RESOURCE_NOT_FOUND");
        assertProblem(addFavorite(UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
        assertThat(addFavorite(soldOut)).hasStatus(204);
        assertThat(ids()).containsExactly(soldOut.toString());
    }

    /** Criterion 15. */
    @Test
    void favoritesArePrivateAndNeedALogin() {
        UUID product = product("10.00", 10).id();
        String path = FAVORITES + "/" + product;
        addFavorite(product);
        UUID other = customer();
        assertThat(ok(call(HttpMethod.GET, FAVORITES + "/ids", other, null))).isEmpty();
        assertThat(call(HttpMethod.DELETE, path, other, null)).hasStatus(204);
        assertThat(ids()).containsExactly(product.toString());

        assertProblem(call(HttpMethod.GET, FAVORITES, null, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.GET, FAVORITES + "/ids", null, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.PUT, path, null, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.DELETE, path, null, null), 401, "AUTH_UNAUTHENTICATED");
    }

    private MvcTestResult addFavorite(UUID productId) {
        return call(HttpMethod.PUT, FAVORITES + "/" + productId, userId, null);
    }

    private MvcTestResult removeFavorite(UUID productId) {
        return call(HttpMethod.DELETE, FAVORITES + "/" + productId, userId, null);
    }

    private List<String> listed(String query) {
        return ok(call(HttpMethod.GET, FAVORITES + query, userId, null))
                .path("content")
                .valueStream()
                .map(product -> product.path("id").asString())
                .toList();
    }

    private List<String> ids() {
        return ok(call(HttpMethod.GET, FAVORITES + "/ids", userId, null))
                .valueStream()
                .map(JsonNode::asString)
                .toList();
    }
}
