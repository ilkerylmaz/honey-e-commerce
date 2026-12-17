package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.application.ReservationExpiry;
import com.kovan.shop.payment.application.PaymentReconciliation;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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

/** Payments and everything that may happen to their order at the same moment (spec F4 §5.7, §11). */
class PaymentConcurrencyTest extends PaymentApiTest {

    private static final int THREADS = 10;
    private static final int ROUNDS = 10;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @Autowired
    private ReservationExpiry expiry;

    @Autowired
    private PaymentReconciliation reconciliation;

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    /** Acceptance criterion 12. */
    @Test
    void theSameCallbackManyTimesChargesOnce() throws Exception {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);

        List<MvcTestResult> results = together(Collections.nCopies(THREADS, () -> callback(answer)));

        assertThat(results).allSatisfy(result -> assertResultPage(result, number));
        assertThat(gateway.charges(number + "-1")).isEqualTo(1);
        assertThat(status(number)).isEqualTo("PAID");
        assertThat(history(number)).hasSize(2);
        assertThat(cartQuantity(buyer, variant)).isZero();
    }

    @Test
    void theSameStartManyTimesIsOneAttempt() throws Exception {
        String number = order();
        String key = UUID.randomUUID().toString();

        List<MvcTestResult> results =
                together(Collections.nCopies(THREADS, () -> start(buyer, number, key, cardBody(GOOD_CARD))));

        assertThat(results.stream().map(result -> result.getResponse().getStatus()))
                .containsOnly(201, 409)
                .containsOnlyOnce(201);
        assertThat(attempts(number)).containsExactly("1 THREEDS_PENDING -");
    }

    @Test
    void manyStartsLeaveOneOpenAttempt() throws Exception {
        String number = order();

        together(Collections.nCopies(THREADS, () -> start(number, GOOD_CARD)));

        assertThat(attempts(number)).hasSize(THREADS);
        assertThat(attempts(number).stream().filter(attempt -> attempt.contains("THREEDS_PENDING")))
                .hasSize(1);
    }

    /**
     * The customer gives up in one tab while another one starts to pay. Whoever comes first, the order ends cancelled,
     * the stock comes back once and a bank page that was still handed out charges nothing.
     */
    @Test
    void aCancellationAgainstAStartedPayment() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Buyer who = buyer();
            buyer = who;
            String number = order();

            List<MvcTestResult> results = together(List.of(
                    () -> call(HttpMethod.POST, ORDERS + "/" + number + "/cancel", who),
                    () -> start(who, number, UUID.randomUUID().toString(), cardBody(GOOD_CARD))));

            assertThat(results.get(0)).hasStatusOk();
            MvcTestResult payment = results.get(1);
            if (payment.getResponse().getStatus() == 201) {
                assertResultPage(callback(bankAnswer(providerPaymentId(payment), RIGHT_CODE)), number);
                assertThat(attempts(number)).containsExactly("1 FAILED ORDER_EXPIRED");
            } else {
                assertProblem(payment, 409, "ORDER_NOT_PAYABLE");
                assertThat(attempts(number)).isEmpty();
            }
            assertThat(gateway.charges(number + "-1")).isZero();
            assertThat(status(number)).isEqualTo("CANCELLED");
            assertThat(stock(variant)).isEqualTo(5);
        }
    }

    /**
     * The customer comes back from the bank while the order expires, is cancelled, replaced and looked at. Either it is
     * paid, or nothing was charged and the stock is free again.
     */
    @Test
    void aCallbackAgainstEverythingThatClosesTheOrder() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Buyer who = buyer();
            buyer = who;
            String number = order();
            UUID bought = variant;
            Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);

            List<Callable<MvcTestResult>> actions = new ArrayList<>(List.of(
                    () -> callback(answer),
                    () -> call(HttpMethod.POST, ORDERS + "/" + number + "/cancel", who),
                    () -> call(HttpMethod.GET, "/api/v1/cart", who)));
            // Every second round a new checkout joins in; it may replace the order or find an empty cart.
            if (round % 2 == 1) {
                actions.add(() -> checkout(who, UUID.randomUUID(), "249.00"));
            }
            List<MvcTestResult> results = together(actions);

            assertResultPage(results.getFirst(), number);
            assertThat(results)
                    .allSatisfy(result ->
                            assertThat(result.getResponse().getStatus()).isLessThan(500));
            boolean charged = gateway.charges(number + "-1") == 1;
            assertThat(status(number)).isEqualTo(charged ? "PAID" : "CANCELLED");
            int pending = jdbc.sql(
                            "SELECT count(*) FROM shop.orders WHERE user_id = :id AND status = 'PENDING_PAYMENT'")
                    .param("id", who.id())
                    .query(Integer.class)
                    .single();
            assertThat(stock(bought)).isEqualTo(5 - (charged ? 2 : 0) - 2 * pending);
        }
    }

    /** The callback has one moment left, or one too little. */
    @Test
    void aCallbackAgainstTheExpiryJob() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            buyer = buyer();
            String number = order();
            Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);
            jdbc.sql("UPDATE shop.orders SET reserved_until = :until WHERE order_number = :number")
                    .param("until", Timestamp.from(clock.instant().plusMillis(15)))
                    .param("number", number)
                    .update();

            together(List.of(() -> callback(answer), () -> {
                for (int run = 0; run < 5; run++) {
                    expiry.run();
                    Thread.sleep(5);
                }
                return null;
            }));
            clock.advance(Duration.ofSeconds(1));
            expiry.run();

            boolean charged = gateway.charges(number + "-1") == 1;
            assertThat(status(number)).isEqualTo(charged ? "PAID" : "EXPIRED");
            assertThat(stock(variant)).isEqualTo(charged ? 3 : 5);
        }
    }

    /** The job asks just when the answer to the charge comes in, and so does a second instance of the job. */
    @Test
    void aPaymentIsSettledOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            buyer = buyer();
            String number = order();
            String paymentId = started(number, GOOD_CARD);
            gateway.loseAnswer(number + "-1");
            callback(bankAnswer(paymentId, RIGHT_CODE));
            clock.advance(Duration.ofMinutes(2));

            together(Collections.nCopies(4, () -> {
                reconciliation.run();
                return null;
            }));

            assertThat(history(number)).hasSize(2);
            assertThat(status(number)).isEqualTo("PAID");
            assertThat(jdbc.sql("""
                            SELECT count(*) FROM shop.payment_transactions t JOIN shop.payments p ON p.id = t.payment_id
                            WHERE p.conversation_id = :id
                            """)
                            .param("id", number + "-1")
                            .query(Integer.class)
                            .single())
                    .isEqualTo(2);
            clock.reset();
        }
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
