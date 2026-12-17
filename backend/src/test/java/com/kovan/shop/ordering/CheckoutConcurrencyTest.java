package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.application.ReservationExpiry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Checkouts, cancellations and the expiry job at the same moment (spec F4 §5.7, §11). */
class CheckoutConcurrencyTest extends OrderingApiTest {

    private static final int THREADS = 10;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @Autowired
    private ReservationExpiry expiry;

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    /** Acceptance criterion 4. */
    @Test
    void theLastPieceIsSoldOnce() throws Exception {
        for (int round = 0; round < 3; round++) {
            UUID last = variant("100.00", 1);
            List<Callable<MvcTestResult>> checkouts = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Buyer who = buyer();
                inCart(who, last, 1);
                checkouts.add(() -> checkout(who, UUID.randomUUID(), "149.00"));
            }

            List<MvcTestResult> results = together(checkouts);

            assertThat(statuses(results)).containsOnly(201, 409).containsOnlyOnce(201);
            assertThat(stock(last)).isZero();
        }
    }

    /** Acceptance criterion 5. */
    @Test
    void cartsInOppositeOrderDoNotDeadlock() throws Exception {
        for (int round = 0; round < 3; round++) {
            List<UUID> variants =
                    List.of(variant("10.00", 100), variant("10.00", 100), variant("10.00", 100), variant("10.00", 100));
            List<Callable<MvcTestResult>> checkouts = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Buyer who = buyer();
                (i % 2 == 0 ? variants : variants.reversed()).forEach(variant -> inCart(who, variant, 1));
                checkouts.add(() -> checkout(who, UUID.randomUUID(), "89.00"));
            }

            assertThat(statuses(together(checkouts))).containsOnly(201);

            assertThat(variants)
                    .allSatisfy(variant -> assertThat(stock(variant)).isEqualTo(100 - THREADS));
        }
    }

    /** Acceptance criterion 8. */
    @Test
    void theSameRequestAtTheSameTimeIsOneOrder() throws Exception {
        UUID variant = variant("100.00", 50);
        inCart(buyer, variant, 1);
        UUID key = UUID.randomUUID();

        List<MvcTestResult> results = together(Collections.nCopies(THREADS, () -> checkout(buyer, key, "149.00")));

        assertThat(results.stream().map(result -> number(placed(result))).distinct())
                .hasSize(1);
        assertThat(orderCount(buyer)).isEqualTo(1);
        assertThat(stock(variant)).isEqualTo(49);
    }

    /** One customer, two tabs: the later order replaces the earlier one, and the stock adds up. */
    @Test
    void differentRequestsOfOneCustomerLeaveOneUnpaidOrder() throws Exception {
        UUID variant = variant("100.00", 1);
        inCart(buyer, variant, 1);

        List<MvcTestResult> results = together(Collections.nCopies(THREADS, () -> checkout("149.00")));

        // Three unpaid orders are allowed; the limit holds although all ask at the same moment.
        assertThat(statuses(results)).containsOnly(201, 429);
        assertThat(statuses(results).stream().filter(status -> status == 201)).hasSize(3);
        assertThat(jdbc.sql("SELECT count(*) FROM shop.orders WHERE user_id = :id AND status = 'PENDING_PAYMENT'")
                        .param("id", buyer.id())
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
        assertThat(stock(variant)).isZero();
    }

    /** Whoever comes first closes the order; the stock comes back exactly once. */
    @Test
    void cancellationExpiryAndANewCheckoutDoNotGiveStockBackTwice() throws Exception {
        for (int round = 0; round < 10; round++) {
            Buyer who = buyer();
            UUID variant = variant("100.00", 5);
            inCart(who, variant, 2);
            String number = number(placed(checkout(who, UUID.randomUUID(), "249.00")));
            clock.advance(Duration.ofMinutes(16));

            List<Callable<MvcTestResult>> actions = List.of(
                    () -> call(HttpMethod.POST, ORDERS + "/" + number + "/cancel", who),
                    () -> {
                        expiry.run();
                        return null;
                    },
                    () -> checkout(who, UUID.randomUUID(), "249.00"),
                    () -> call(HttpMethod.GET, "/api/v1/cart", who));
            List<MvcTestResult> results = together(actions);

            assertThat(results.get(0).getResponse().getStatus()).isIn(200, 409);
            assertThat(results.get(2)).hasStatus(201);
            assertThat(results.get(3)).hasStatusOk();
            assertThat(status(number)).isIn("CANCELLED", "EXPIRED");
            assertThat(history(number)).hasSize(2);
            assertThat(stock(variant)).isEqualTo(3);
            assertThat(cartQuantity(who, variant)).isEqualTo(2);
        }
    }

    private static List<Integer> statuses(List<MvcTestResult> results) {
        return results.stream().map(result -> result.getResponse().getStatus()).toList();
    }

    /** Starts all at the same moment and waits for their results, in the same order. */
    private <T> List<T> together(List<Callable<T>> actions) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> calls = new ArrayList<>();
        for (Callable<T> action : actions) {
            calls.add(pool.submit(() -> {
                start.await();
                return action.call();
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> call : calls) {
            results.add(call.get(30, TimeUnit.SECONDS));
        }
        return results;
    }
}
