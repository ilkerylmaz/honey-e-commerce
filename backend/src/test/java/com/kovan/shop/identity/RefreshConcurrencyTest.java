package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.identity.domain.OpaqueToken;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Spec §5 refresh rotation under concurrency: the same token sent twice at once (the failure the frontend's Web Locks
 * exist to prevent) is one rotation and one reuse detection, never two live successors.
 */
class RefreshConcurrencyTest extends AuthApiTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void sameTokenSentTwiceAtOnceRotatesOnceAndThenEndsTheSession() throws Exception {
        Session session = newSession();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            calls.add(pool.submit(() -> {
                start.await();
                return postWithCookie("/refresh", session.refreshToken());
            }));
        }
        start.countDown();

        List<MvcTestResult> results = new ArrayList<>();
        for (Future<MvcTestResult> call : calls) {
            results.add(call.get(30, TimeUnit.SECONDS));
        }

        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).containsOnly(200, 401).containsOnlyOnce(200);
        // The one successor was handed out, but the reuse the others caused revoked the whole family.
        UUID family = jdbc.sql("SELECT family_id FROM shop.refresh_tokens WHERE token_hash = :hash")
                .param("hash", OpaqueToken.hash(session.refreshToken()))
                .query(UUID.class)
                .single();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.refresh_tokens WHERE family_id = :id AND revoked_at IS NULL")
                        .param("id", family)
                        .query(Integer.class)
                        .single())
                .isZero();
        String successor = results.stream()
                .filter(r -> r.getResponse().getStatus() == 200)
                .map(AuthApiTest::refreshCookieValue)
                .findFirst()
                .orElseThrow();
        assertProblem(postWithCookie("/refresh", successor), 401, "AUTH_REFRESH_INVALID");
    }
}
