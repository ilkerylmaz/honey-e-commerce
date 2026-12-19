package com.kovan.shop.catalog.application.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.IntegrationTest;
import com.kovan.shop.TestUsers;
import com.kovan.shop.catalog.CatalogAdminAction;
import com.kovan.shop.catalog.infrastructure.ProductImageRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.storage.FileStorage;
import com.kovan.shop.storage.FileStorageException;
import java.io.InputStream;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The shape of an upload (security review M1/M2): the file is stored outside any transaction, the row is inserted in a
 * short one afterwards, and a failure of that step deletes the stored file again. The service is built here with a
 * storage that records what it sees and an event publisher that can fail inside the transaction.
 */
class UploadTransactionTest extends IntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @Autowired
    private ProductImageRepository images;

    @Autowired
    private ProductRepository products;

    @Autowired
    private InMemoryFileStorage files;

    @Autowired
    private IdentityApi identity;

    @Autowired
    private Clock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private JdbcClient jdbc;

    /** Delegates to the in-memory storage and records, for each put, whether a transaction was active. */
    private static final class RecordingStorage implements FileStorage {

        final FileStorage delegate;
        final List<Boolean> transactionActiveDuringPut = new ArrayList<>();
        final List<String> deleted = new ArrayList<>();
        RuntimeException putFailure;

        RecordingStorage(FileStorage delegate) {
            this.delegate = delegate;
        }

        @Override
        public void put(String key, InputStream content, long contentLength, String contentType) {
            transactionActiveDuringPut.add(TransactionSynchronizationManager.isActualTransactionActive());
            delegate.put(key, content, contentLength, contentType);
            if (putFailure != null) {
                // The file arrived, but the caller hears of a failure (e.g. the response was lost).
                throw putFailure;
            }
        }

        @Override
        public void delete(String key) {
            deleted.add(key);
            delegate.delete(key);
        }

        @Override
        public String publicUrl(String key) {
            return delegate.publicUrl(key);
        }
    }

    private ProductImageService service(RecordingStorage storage, ApplicationEventPublisher publisher) {
        return new ProductImageService(images, products, storage, identity, publisher, clock, transactionManager);
    }

    private static ImageUploadCommand png() {
        return new ImageUploadCommand(new ByteArrayResource(PNG), PNG.length, null);
    }

    private UUID insertProduct() {
        UUID categoryId = jdbc.sql("""
                        INSERT INTO shop.categories (sort_order, is_active, created_at, updated_at)
                        VALUES (0, true, now(), now()) RETURNING id
                        """).query(UUID.class).single();
        return jdbc.sql("""
                        INSERT INTO shop.products (category_id, product_type, tax_rate, created_at, updated_at)
                        VALUES (:categoryId, 'HONEY', 1, now(), now()) RETURNING id
                        """).param("categoryId", categoryId).query(UUID.class).single();
    }

    private long rows(UUID productId) {
        return jdbc.sql("SELECT count(*) FROM shop.product_images WHERE product_id = :id")
                .param("id", productId)
                .query(Long.class)
                .single();
    }

    @Test
    void fileIsStoredOutsideAnyTransaction() {
        RecordingStorage storage = new RecordingStorage(files);
        UUID productId = insertProduct();

        service(storage, events).upload(TestUsers.insert(jdbc), productId, png());

        assertThat(storage.transactionActiveDuringPut).containsExactly(false);
        assertThat(storage.deleted).isEmpty();
        assertThat(rows(productId)).isEqualTo(1);
    }

    /** Anything that fails inside the short transaction rolls the row back and deletes the stored file. */
    @Test
    void failedInsertDeletesTheStoredFile() {
        RecordingStorage storage = new RecordingStorage(files);
        UUID productId = insertProduct();
        ApplicationEventPublisher failing = event -> {
            if (event instanceof CatalogAdminAction) {
                throw new IllegalStateException("listener failed");
            }
        };

        assertThatThrownBy(() -> service(storage, failing).upload(UUID.randomUUID(), productId, png()))
                .hasMessage("listener failed");

        assertThat(storage.deleted).hasSize(1);
        assertThat(files.contains(storage.deleted.getFirst())).isFalse();
        assertThat(rows(productId)).isZero();
    }

    /** A failed put may still have stored the file (lost response), so it is deleted too. */
    @Test
    void failedPutIsFollowedByADelete() {
        RecordingStorage storage = new RecordingStorage(files);
        storage.putFailure = new FileStorageException("response lost");
        UUID productId = insertProduct();

        assertThatThrownBy(() -> service(storage, events).upload(TestUsers.insert(jdbc), productId, png()))
                .isInstanceOf(FileStorageException.class);

        assertThat(storage.deleted).hasSize(1);
        assertThat(files.contains(storage.deleted.getFirst())).isFalse();
        assertThat(rows(productId)).isZero();
    }

    /** Rejected uploads never reach the storage. */
    @Test
    void invalidUploadsStoreNothing() {
        RecordingStorage storage = new RecordingStorage(files);
        UUID productId = insertProduct();
        byte[] pdf = "%PDF-1.7".getBytes();

        assertThatThrownBy(() -> service(storage, events)
                        .upload(
                                UUID.randomUUID(),
                                productId,
                                new ImageUploadCommand(new ByteArrayResource(pdf), pdf.length, null)))
                .hasMessage("IMAGE_UNSUPPORTED_TYPE");
        assertThatThrownBy(() -> service(storage, events).upload(UUID.randomUUID(), UUID.randomUUID(), png()))
                .hasMessage("RESOURCE_NOT_FOUND");

        assertThat(storage.transactionActiveDuringPut).isEmpty();
    }
}
