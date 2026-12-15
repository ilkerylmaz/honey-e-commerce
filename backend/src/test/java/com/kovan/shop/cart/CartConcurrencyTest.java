package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.cart.application.FavoriteService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Requests of one user at the same time, e.g. from two tabs (spec F3 §5.2, acceptance criterion 12). */
class CartConcurrencyTest extends CartApiTest {

    private static final int ROUNDS = 5;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    /** Criterion 12; the user has no cart yet, so creating it races as well. */
    @Test
    void concurrentAdditionsAddUp() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            userId = customer();
            UUID honey = variant("10.00", 50);

            assertThat(together(() -> add(honey, 6), () -> add(honey, 6))).containsExactly(200, 200);

            assertThat(lines(ok(getCart()))).containsExactly(line(honey, 10));
        }
    }

    @Test
    void sameMergeFromTwoTabsCountsOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            userId = customer();
            UUID honey = variant("10.00", 50);
            UUID mergeId = UUID.randomUUID();

            assertThat(together(() -> merge(mergeId, item(honey, 2)), () -> merge(mergeId, item(honey, 2))))
                    .containsExactly(200, 200);

            assertThat(lines(ok(getCart()))).containsExactly(line(honey, 2));
        }
    }

    /** Spec F3 §5.2: a merge locks the cart, so an addition at the same moment is not lost. */
    @Test
    void mergeAndAdditionAtOnceBothCount() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            userId = customer();
            UUID honey = variant("10.00", 50);
            UUID pollen = variant("10.00", 50);

            assertThat(together(() -> merge(UUID.randomUUID(), item(honey, 2), item(pollen, 1)), () -> add(honey, 3)))
                    .containsExactly(200, 200);

            assertThat(lines(ok(getCart()))).containsExactlyInAnyOrder(line(honey, 5), line(pollen, 1));
        }
    }

    /** Spec F3 §3 "Favoriler": 200 is the limit, also for two requests at once. */
    @Test
    void concurrentFavoritesCannotPassTheLimit() throws Exception {
        for (int i = 1; i < FavoriteService.MAX_FAVORITES; i++) {
            jdbc.sql("INSERT INTO shop.favorites (user_id, product_id, created_at) VALUES (:user, :product, now())")
                    .param("user", userId)
                    .param("product", product("10.00", 10).id())
                    .update();
        }
        UUID first = product("10.00", 10).id();
        UUID second = product("10.00", 10).id();

        assertThat(together(() -> favorite(first), () -> favorite(second))).containsExactlyInAnyOrder(204, 409);

        assertThat(count("favorites", userId)).isEqualTo(FavoriteService.MAX_FAVORITES);
        assertProblem(favorite(product("10.00", 10).id()), 409, "FAVORITE_LIMIT_REACHED");
    }

    @Test
    void sameFavoriteTwiceAtOnceIsOneRow() throws Exception {
        UUID product = product("10.00", 10).id();

        assertThat(together(() -> favorite(product), () -> favorite(product))).containsExactly(204, 204);

        assertThat(count("favorites", userId)).isEqualTo(1);
    }

    private MvcTestResult favorite(UUID productId) {
        return call(HttpMethod.PUT, FAVORITES + "/" + productId, userId, null);
    }

    /** Starts both at the same moment; returns their statuses. */
    private List<Integer> together(Callable<MvcTestResult> first, Callable<MvcTestResult> second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> results = new ArrayList<>();
        for (Callable<MvcTestResult> call : List.of(first, second)) {
            results.add(pool.submit(() -> {
                start.await();
                return call.call();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<MvcTestResult> result : results) {
            statuses.add(result.get(30, TimeUnit.SECONDS).getResponse().getStatus());
        }
        return statuses;
    }
}
