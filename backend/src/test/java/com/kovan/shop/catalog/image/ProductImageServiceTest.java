package com.kovan.shop.catalog.image;

import static com.kovan.shop.catalog.image.ImageFixtures.imageIds;
import static com.kovan.shop.catalog.image.ImageFixtures.insertProduct;
import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.IntegrationTest;
import com.kovan.shop.TestUsers;
import com.kovan.shop.catalog.application.ImageView;
import com.kovan.shop.catalog.application.image.ImageUploadCommand;
import com.kovan.shop.catalog.application.image.ProductImageService;
import com.kovan.shop.common.domain.DomainException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** What the endpoints cannot show: rollbacks and concurrent uploads. */
class ProductImageServiceTest extends IntegrationTest {

    @Autowired
    private ProductImageService service;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private InMemoryFileStorage files;

    private static ImageUploadCommand png() {
        byte[] bytes = ImageFixtures.png();
        return new ImageUploadCommand(new ByteArrayResource(bytes), bytes.length, null);
    }

    /**
     * The file is stored before the row; when the row's transaction rolls back, the file goes too. Here an outer
     * transaction (which upload joins) is rolled back; UploadTransactionTest covers a failure inside the upload's own
     * transaction and checks that the file is stored outside any transaction.
     */
    @Test
    void rolledBackUploadDeletesItsFile() {
        UUID productId = insertProduct(jdbc);
        Set<String> before = files.keys();
        List<String> keys = new ArrayList<>();

        transaction.executeWithoutResult(status -> {
            ImageView image = service.upload(TestUsers.insert(jdbc), productId, png());
            keys.add(image.url().substring(InMemoryFileStorage.BASE_URL.length()));
            assertThat(files.contains(keys.getFirst())).isTrue();
            status.setRollbackOnly();
        });

        assertThat(files.contains(keys.getFirst())).isFalse();
        assertThat(files.keys()).isEqualTo(before);
        assertThat(imageIds(jdbc, productId)).isEmpty();
    }

    /** A deleted row's file is removed only after commit: a rolled back delete keeps both. */
    @Test
    void rolledBackDeleteKeepsTheFile() {
        UUID productId = insertProduct(jdbc);
        ImageView image = service.upload(TestUsers.insert(jdbc), productId, png());
        String key = image.url().substring(InMemoryFileStorage.BASE_URL.length());

        transaction.executeWithoutResult(status -> {
            service.delete(TestUsers.insertAdmin(jdbc), image.id());
            assertThat(files.contains(key)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(files.contains(key)).isTrue();
        assertThat(imageIds(jdbc, productId)).containsExactly(image.id());
    }

    /**
     * The product row lock serializes the inserts: of four uploads racing for the last two places two win. The losers
     * may pass the early check and store their file; their transaction then refuses the row and deletes the file.
     */
    @Test
    void concurrentUploadsDoNotPassTheLimit() throws Exception {
        UUID productId = insertProduct(jdbc);
        for (int i = 0; i < 6; i++) {
            service.upload(TestUsers.insert(jdbc), productId, png());
        }
        int racers = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < racers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        service.upload(TestUsers.insert(jdbc), productId, png());
                        return "OK";
                    } catch (DomainException ex) {
                        return ex.code();
                    }
                }));
            }
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> result : results) {
                outcomes.add(result.get());
            }

            assertThat(outcomes).containsExactlyInAnyOrder("OK", "OK", "IMAGE_LIMIT_REACHED", "IMAGE_LIMIT_REACHED");
        } finally {
            pool.shutdownNow();
        }
        assertThat(imageIds(jdbc, productId)).hasSize(8);
        // No orphan files: exactly the eight stored rows have a file.
        assertThat(files.keys().stream().filter(key -> key.startsWith("products/" + productId + "/")))
                .hasSize(8);
    }
}
