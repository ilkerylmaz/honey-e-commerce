package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.application.ReservationExpiry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Orders that are not paid in time (spec F4 §5.6). */
class ReservationExpiryTest extends OrderingApiTest {

    @Autowired
    private ReservationExpiry expiry;

    @Autowired
    private TransactionTemplate transaction;

    /** Acceptance criterion 3. */
    @Test
    void givesTheStockBackOnceWhenTheTimeIsOver() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 2);
        String number = number(placed(checkout("249.00")));

        clock.advance(Duration.ofMinutes(14));
        expiry.run();
        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(3);

        clock.advance(Duration.ofMinutes(1));
        expiry.run();
        expiry.run();

        assertThat(status(number)).isEqualTo("EXPIRED");
        assertThat(stock(variant)).isEqualTo(5);
        assertThat(history(number))
                .containsExactly("->PENDING_PAYMENT - customer", "PENDING_PAYMENT>EXPIRED RESERVATION_EXPIRED -");
        assertThat(cartQuantity(buyer, variant)).isEqualTo(2);
        assertProblem(cancel(number), 409, "ORDER_INVALID_TRANSITION");
    }

    /** Acceptance criterion 14. */
    @Test
    void leavesAnOrderAloneWhileItIsBeingPaid() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String number = number(placed(checkout("149.00")));
        startCapture(number);

        clock.advance(Duration.ofHours(2));
        expiry.run();

        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(4);
    }

    /** More than one batch, with failures at its front: every other order still expires. */
    @Test
    void anOrderThatFailsDoesNotStopTheOthers() {
        UUID variant = variant("1.00", 1000);
        inCart(buyer, variant, 1);
        String good = number(placed(checkout("50.00")));
        List<String> numbers = copies(good, 120);
        // Stock can no longer be given back for these: the stock would exceed what an integer holds.
        UUID broken = variant("1.00", Integer.MAX_VALUE);
        List<String> failing = numbers.subList(0, 110);
        for (String number : failing) {
            jdbc.sql("""
                            UPDATE shop.order_items SET variant_id = :variant
                            WHERE order_id = (SELECT id FROM shop.orders WHERE order_number = :number)
                            """).param("variant", broken).param("number", number).update();
        }
        clock.advance(Duration.ofMinutes(16));

        expiry.run();

        assertThat(status(good)).isEqualTo("EXPIRED");
        assertThat(numbers.subList(110, 120))
                .allSatisfy(number -> assertThat(status(number)).isEqualTo("EXPIRED"));
        assertThat(failing).allSatisfy(number -> assertThat(status(number)).isEqualTo("PENDING_PAYMENT"));
        assertThat(stock(variant)).isEqualTo(999 + 11);

        // The next run tries again.
        jdbc.sql("UPDATE shop.product_variants SET stock_quantity = 0 WHERE id = :id")
                .param("id", broken)
                .update();
        expiry.run();
        assertThat(failing).allSatisfy(number -> assertThat(status(number)).isEqualTo("EXPIRED"));
        assertThat(stock(broken)).isEqualTo(110);
    }

    @Test
    void doesNotWaitForAnOrderSomeoneElseIsWorkingOn() throws Exception {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String number = number(placed(checkout("149.00")));
        clock.advance(Duration.ofMinutes(16));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<?> other = pool.submit(() -> transaction.executeWithoutResult(status -> {
                jdbc.sql("SELECT id FROM shop.orders WHERE order_number = :number FOR UPDATE")
                        .param("number", number)
                        .query(UUID.class)
                        .single();
                locked.countDown();
                await(done);
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            try {
                expiry.run();
                assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
            } finally {
                done.countDown();
            }
            other.get(10, TimeUnit.SECONDS);
        }

        expiry.run();
        assertThat(status(number)).isEqualTo("EXPIRED");
    }

    /** Copies of an unpaid order, each for a customer of its own. */
    private List<String> copies(String number, int count) {
        List<String> copies = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID owner = buyer().id();
            String copy = "KV-2026-"
                    + (500_000_000L
                            + jdbc.sql("SELECT nextval('shop.order_number_seq')")
                                    .query(Long.class)
                                    .single());
            UUID id = jdbc.sql("""
                            INSERT INTO shop.orders (order_number, user_id, status, currency, subtotal, shipping_fee,
                                tax_total, grand_total, shipping_tax_rate, shipping_address, billing_address,
                                checkout_key, checkout_request_hash, placed_at, reserved_until)
                            SELECT :copy, :owner, status, currency, subtotal, shipping_fee, tax_total, grand_total,
                                shipping_tax_rate, shipping_address, billing_address, gen_random_uuid(),
                                checkout_request_hash, placed_at, reserved_until
                            FROM shop.orders WHERE order_number = :number RETURNING id
                            """)
                    .param("copy", copy)
                    .param("owner", owner)
                    .param("number", number)
                    .query(UUID.class)
                    .single();
            jdbc.sql("""
                            INSERT INTO shop.order_items (order_id, variant_id, line_no, sku, product_name,
                                product_slug, weight_grams, unit_price, tax_rate, quantity, line_total, tax_amount)
                            SELECT :id, variant_id, line_no, sku, product_name, product_slug, weight_grams, unit_price,
                                tax_rate, quantity, line_total, tax_amount
                            FROM shop.order_items
                            WHERE order_id = (SELECT id FROM shop.orders WHERE order_number = :number)
                            """).param("id", id).param("number", number).update();
            copies.add(copy);
        }
        // In the order the job sees them, so that the first ones fill its first batch.
        return jdbc.sql("SELECT order_number FROM shop.orders WHERE order_number IN (:numbers) ORDER BY id")
                .param("numbers", copies)
                .query(String.class)
                .list();
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
