package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.AsyncTasks;
import com.kovan.shop.RecordingMailSender;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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

/** Several admins and one order. Acceptance criterion 3 (spec F5). */
class AdminOrderConcurrencyTest extends AdminOrderApiTest {

    private static final int THREADS = 5;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @Autowired
    private RecordingMailSender mails;

    @Autowired
    private AsyncTasks tasks;

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void onlyOneAdminShipsTheOrder() throws Exception {
        String number = paidOrder();
        String email =
                ok(step(number, "preparation")).path("customer").path("email").asString();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            UUID who = newAdmin();
            String body = shipment("Kargo " + i, "1");
            calls.add(pool.submit(() -> {
                start.await();
                return asAdmin(who, HttpMethod.POST, "/" + number + "/shipment", body);
            }));
        }
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<MvcTestResult> call : calls) {
            statuses.add(call.get(30, TimeUnit.SECONDS).getResponse().getStatus());
        }

        assertThat(statuses).containsOnly(200, 409).containsOnlyOnce(200);
        assertThat(history(number))
                .containsOnlyOnce("PREPARING>SHIPPED - other")
                .hasSize(3);
        assertThat(logs(number)).hasSize(2);
        tasks.awaitIdle();
        assertThat(mails.sentTo(email)).hasSize(1);
    }
}
