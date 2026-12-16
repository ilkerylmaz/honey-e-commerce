package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.CatalogFixtures.Variant;
import com.kovan.shop.common.domain.DomainException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Orders that want the same stock at the same moment (ADR-0005, spec F4 acceptance criteria 4 and 5). */
class StockConcurrencyTest extends CatalogApiTest {

    private static final int THREADS = 10;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @Autowired
    private CatalogApi catalog;

    @Autowired
    private TransactionTemplate transaction;

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void theLastPieceIsTakenOnce() throws Exception {
        for (int round = 0; round < 3; round++) {
            UUID last = variant(1);

            List<Boolean> taken = together(Collections.nCopies(THREADS, Map.of(last, -1)));

            assertThat(taken).filteredOn(success -> success).hasSize(1);
            assertThat(stock(last)).isZero();
        }
    }

    /** Without one order of locking for all, two of these would wait for each other and Postgres would kill one. */
    @Test
    void variantsInOppositeOrderDoNotDeadlock() throws Exception {
        for (int round = 0; round < 10; round++) {
            List<UUID> variants = List.of(variant(100), variant(100), variant(100), variant(100));
            List<Map<UUID, Integer>> orders = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Map<UUID, Integer> changes = new LinkedHashMap<>();
                (i % 2 == 0 ? variants : variants.reversed()).forEach(id -> changes.put(id, -1));
                orders.add(changes);
            }

            assertThat(together(orders)).containsOnly(true);

            assertThat(variants).allSatisfy(id -> assertThat(stock(id)).isEqualTo(100 - THREADS));
        }
    }

    /** Starts all at the same moment; whether each got its stock. Any other failure fails the test. */
    private List<Boolean> together(List<Map<UUID, Integer>> orders) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> calls = new ArrayList<>();
        for (Map<UUID, Integer> changes : orders) {
            calls.add(pool.submit(() -> {
                start.await();
                try {
                    transaction.executeWithoutResult(status -> catalog.changeStock(changes));
                    return true;
                } catch (DomainException ex) {
                    return false;
                }
            }));
        }
        start.countDown();
        List<Boolean> results = new ArrayList<>();
        for (Future<Boolean> call : calls) {
            results.add(call.get(30, TimeUnit.SECONDS));
        }
        return results;
    }

    private UUID variant(int stock) {
        return fixtures.product(fixtures.category().id())
                .variant(new Variant(250, null, null, "10.00", null, stock, 5, true, 0))
                .create()
                .variantIds()
                .getFirst();
    }

    private int stock(UUID variantId) {
        return jdbc.sql("SELECT stock_quantity FROM shop.product_variants WHERE id = :id")
                .param("id", variantId)
                .query(Integer.class)
                .single();
    }
}
