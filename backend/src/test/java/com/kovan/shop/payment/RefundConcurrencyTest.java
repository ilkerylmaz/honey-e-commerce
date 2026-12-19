package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.application.RefundResult;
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
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Several admins and the money of one order (spec F5 §5.3, §11). */
class RefundConcurrencyTest extends RefundApiTest {

    private static final int THREADS = 5;
    private static final int ROUNDS = 8;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    private List<Integer> together(List<Callable<MvcTestResult>> calls) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> running = new ArrayList<>();
        for (Callable<MvcTestResult> call : calls) {
            running.add(pool.submit(() -> {
                start.await();
                return call.call();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<MvcTestResult> result : running) {
            statuses.add(result.get(30, TimeUnit.SECONDS).getResponse().getStatus());
        }
        return statuses;
    }

    /** Acceptance criterion 14. */
    @Test
    void theMoneyGoesBackOnce() throws Exception {
        String number = paid(GOOD_CARD);

        List<Integer> statuses = together(Collections.nCopies(THREADS, () -> cancellation(number)));

        assertThat(statuses).containsOnly(200, 409).containsOnlyOnce(200);
        assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
        assertThat(refunds(number)).containsExactly("1 CANCEL SUCCEEDED -");
        assertThat(stock(variant)).isEqualTo(5);
    }

    /** Two clicks on "try again" ask the provider once. */
    @Test
    void anOpenRefundIsTriedAgainOnce() throws Exception {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT, TIMEOUT);
        ok(cancellation(number));
        aMinuteLater();

        List<Integer> statuses = together(Collections.nCopies(THREADS, () -> retry(number)));

        assertThat(statuses).containsOnly(200, 409).containsOnlyOnce(200);
        assertThat(gateway.refundCalls(number + "-R1")).hasSize(2);
    }

    /** Acceptance criterion 15: never cancelled and on its way to the customer. */
    @Test
    void cancelledOrMovedOn() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            buyer = buyer();
            String number = paid(GOOD_CARD);
            ok(step(number, "preparation"));

            List<Integer> statuses = together(List.of(
                    () -> cancellation(number),
                    () -> asAdmin(admin, HttpMethod.POST, "/" + number + "/shipment", "{}")));

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            boolean cancelled = statuses.getFirst() == 200;
            assertThat(status(number)).isEqualTo(cancelled ? "CANCELLED" : "SHIPPED");
            assertThat(stock(variant)).isEqualTo(cancelled ? 5 : 3);
            assertThat(gateway.refundCalls(number + "-R1")).hasSize(cancelled ? 1 : 0);
        }
    }

    /** Acceptance criterion 15: an order in preparation can still be cancelled, a cancelled one is not prepared. */
    @Test
    void cancelledWhileItIsPrepared() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            buyer = buyer();
            String number = paid(GOOD_CARD);

            List<Integer> statuses = together(List.of(() -> cancellation(number), () -> step(number, "preparation")));

            assertThat(statuses.getFirst()).isEqualTo(200);
            assertThat(statuses.getLast()).isIn(200, 409);
            boolean prepared = statuses.getLast() == 200;
            assertThat(history(number)).last().isEqualTo((prepared ? "PREPARING" : "PAID") + ">CANCELLED ADMIN other");
            assertThat(status(number)).isEqualTo("CANCELLED");
            assertThat(stock(variant)).isEqualTo(5);
            assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
        }
    }

    /** The answer of a request arrives after an admin has asked again: nothing is asked for twice from then on. */
    @Test
    void aLateSuccessCounts() throws Exception {
        String number = paid(GOOD_CARD);
        UUID other = newAdmin();
        CountDownLatch asked = new CountDownLatch(1);
        CountDownLatch answered = new CountDownLatch(1);
        gateway.onRefund(
                number + "-R1",
                () -> {
                    asked.countDown();
                    await(answered);
                    return new RefundResult.Refunded("late");
                },
                REFUSAL);
        Future<MvcTestResult> first = pool.submit(() -> cancellation(number));
        assertThat(asked.await(30, TimeUnit.SECONDS)).isTrue();
        aMinuteLater();

        assertThat(ok(asAdmin(other, HttpMethod.POST, "/" + number + "/refund/retry", null))
                        .path("status")
                        .asString())
                .isEqualTo("PENDING");
        answered.countDown();

        assertThat(ok(first.get(30, TimeUnit.SECONDS)).path("status").asString())
                .isEqualTo("SUCCEEDED");
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(stock(variant)).isEqualTo(5);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
