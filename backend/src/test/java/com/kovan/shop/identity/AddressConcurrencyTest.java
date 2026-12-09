package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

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

/**
 * Spec §6.1 "Adresler": every write locks the user row first, so "exactly one default address" holds for concurrent
 * moves and deletes too (AddressTest covers concurrent additions).
 */
class AddressConcurrencyTest extends AuthApiTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(6);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void concurrentMovesAndDeletionOfTheDefaultLeaveExactlyOne() throws Exception {
        for (int round = 0; round < 3; round++) {
            Session session = newSession();
            String token = session.accessToken();
            String first = id(postAs(token, ADDRESSES, addressBody("Bir", null)));
            String second = id(postAs(token, ADDRESSES, addressBody("İki", null)));
            String third = id(postAs(token, ADDRESSES, addressBody("Üç", null)));
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> calls = new ArrayList<>();
            calls.add(submit(start, () -> status(putAs(token, ADDRESSES + "/" + second, addressBody("İki", true)))));
            calls.add(submit(start, () -> status(putAs(token, ADDRESSES + "/" + third, addressBody("Üç", true)))));
            calls.add(submit(start, () -> status(putAs(token, ADDRESSES + "/" + second, addressBody("İki", true)))));
            calls.add(submit(start, () -> status(deleteAs(token, ADDRESSES + "/" + first))));
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> call : calls) {
                statuses.add(call.get(30, TimeUnit.SECONDS));
            }

            assertThat(statuses).containsExactly(200, 200, 200, 204);
            assertThat(count(session.userId(), "")).isEqualTo(2);
            assertThat(count(session.userId(), " AND is_default")).isEqualTo(1);
        }
    }

    private Future<Integer> submit(CountDownLatch start, Callable<Integer> call) {
        return pool.submit(() -> {
            start.await();
            return call.call();
        });
    }

    private static int status(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        return result.getResponse().getStatus();
    }

    private String id(org.springframework.test.web.servlet.assertj.MvcTestResult created) {
        assertThat(created).hasStatus(201);
        return body(created).get("id").asString();
    }

    private int count(UUID userId, String extra) {
        return jdbc.sql("SELECT count(*) FROM shop.addresses WHERE user_id = :id" + extra)
                .param("id", userId)
                .query(Integer.class)
                .single();
    }
}
