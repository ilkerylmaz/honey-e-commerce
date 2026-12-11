package com.kovan.shop.catalog;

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
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Concurrent admin writes (spec F2 §6.1, acceptance criteria 19–20): when two requests race for the same slug or SKU,
 * one wins and the other gets the same 409 as after the pre-check; the database's unique keys hold the line. Two edits
 * from the same version: one wins, the other gets 409 CONCURRENT_MODIFICATION. Several rounds, so that both the
 * pre-check path and the lost-insert path are likely to be taken.
 */
class CatalogRaceTest extends CatalogApiTest {

    private static final int ROUNDS = 4;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void sameCategorySlugTwice() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String body = categoryBody(CatalogFixtures.uniqueSlug("yaris"), true);
            assertOneWins(() -> adminPost("/categories", body), 201, "CATEGORY_SLUG_TAKEN");
        }
    }

    @Test
    void sameProductSlugTwice() throws Exception {
        UUID categoryId = createCategory();
        for (int round = 0; round < ROUNDS; round++) {
            String slug = CatalogFixtures.uniqueSlug("yaris");
            assertOneWins(
                    () -> adminPost(
                            "/products",
                            productBody(
                                    categoryId, slug, "Bal", variantBody(CatalogFixtures.uniqueSku(), 250, null, "1"))),
                    201,
                    "PRODUCT_SLUG_TAKEN");
        }
    }

    @Test
    void sameSkuTwice() throws Exception {
        UUID categoryId = createCategory();
        for (int round = 0; round < ROUNDS; round++) {
            String sku = CatalogFixtures.uniqueSku();
            String first = productId(categoryId);
            String second = productId(categoryId);
            List<MvcTestResult> results = race(
                    () -> adminPost("/products/" + first + "/variants", variantBody(sku, 250, null, "1")),
                    () -> adminPost("/products/" + second + "/variants", variantBody(sku, 250, null, "1")));
            assertOneOf(results, 201, "SKU_TAKEN");
        }
    }

    @Test
    void sameVariantSizeTwice() throws Exception {
        UUID categoryId = createCategory();
        for (int round = 0; round < ROUNDS; round++) {
            String product = productId(categoryId);
            List<MvcTestResult> results = race(
                    () -> adminPost(
                            "/products/" + product + "/variants",
                            variantBody(CatalogFixtures.uniqueSku(), 500, "GLASS", "1")),
                    () -> adminPost(
                            "/products/" + product + "/variants",
                            variantBody(CatalogFixtures.uniqueSku(), 500, "GLASS", "1")));
            assertOneOf(results, 201, "VARIANT_DUPLICATE");
        }
    }

    /** Criterion 20. */
    @Test
    void twoEditsFromTheSameVersion() throws Exception {
        UUID categoryId = createCategory();
        for (int round = 0; round < ROUNDS; round++) {
            String product = productId(categoryId);
            String variant = body(adminPost(
                            "/products/" + product + "/variants",
                            variantBody(CatalogFixtures.uniqueSku(), 250, null, "1")))
                    .path("id")
                    .asString();
            assertOneWins(() -> adminPut("/variants/" + variant + "/stock", """
                            {"quantity":7,"version":0}"""), 200, "CONCURRENT_MODIFICATION");
        }
    }

    private String productId(UUID categoryId) {
        MvcTestResult created =
                adminPost("/products", productBody(categoryId, CatalogFixtures.uniqueSlug("yaris"), "Bal"));
        assertThat(created).hasStatus(201);
        return body(created).path("id").asString();
    }

    private void assertOneWins(Supplier<MvcTestResult> request, int success, String conflict) throws Exception {
        assertOneOf(race(request, request), success, conflict);
    }

    private static void assertOneOf(List<MvcTestResult> results, int success, String conflict) {
        assertThat(results)
                .extracting(result -> result.getResponse().getStatus())
                .containsExactlyInAnyOrder(success, 409);
        MvcTestResult lost = results.stream()
                .filter(result -> result.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertProblem(lost, 409, conflict);
    }

    private List<MvcTestResult> race(Supplier<MvcTestResult> first, Supplier<MvcTestResult> second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> calls = new ArrayList<>();
        calls.add(submit(start, first::get));
        calls.add(submit(start, second::get));
        start.countDown();
        List<MvcTestResult> results = new ArrayList<>();
        for (Future<MvcTestResult> call : calls) {
            results.add(call.get(30, TimeUnit.SECONDS));
        }
        return results;
    }

    private Future<MvcTestResult> submit(CountDownLatch start, Callable<MvcTestResult> call) {
        return pool.submit(() -> {
            start.await();
            return call.call();
        });
    }
}
