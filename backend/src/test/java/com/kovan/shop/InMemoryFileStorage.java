package com.kovan.shop;

import com.kovan.shop.storage.FileStorage;
import com.kovan.shop.storage.FileStorageException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stands in for the storage adapters in integration tests: files live in memory, URLs point at a fixed test host.
 * Files of all tests of the shared context accumulate, so look them up by key. Tests can make the next operations fail.
 */
public final class InMemoryFileStorage implements FileStorage {

    public static final String BASE_URL = "http://files.test/media/";

    private final Map<String, StoredFile> files = new ConcurrentHashMap<>();
    private final AtomicReference<RuntimeException> failure = new AtomicReference<>();

    @Override
    public void put(String key, InputStream content, long contentLength, String contentType) {
        Objects.requireNonNull(key, "key");
        throwIfFailing();
        try {
            byte[] bytes = content.readAllBytes();
            if (bytes.length != contentLength) {
                throw new FileStorageException("Length mismatch for " + key);
            }
            files.put(key, new StoredFile(bytes, contentType));
        } catch (IOException ex) {
            throw new FileStorageException("Could not read " + key, ex);
        }
    }

    @Override
    public void delete(String key) {
        Objects.requireNonNull(key, "key");
        throwIfFailing();
        files.remove(key);
    }

    @Override
    public String publicUrl(String key) {
        return BASE_URL + key;
    }

    public Optional<StoredFile> get(String key) {
        return Optional.ofNullable(files.get(key));
    }

    public boolean contains(String key) {
        return files.containsKey(key);
    }

    public Set<String> keys() {
        return Set.copyOf(files.keySet());
    }

    /** Every put and delete fails with {@code ex} until {@link #recover()}. */
    public void failWith(RuntimeException ex) {
        failure.set(ex);
    }

    public void recover() {
        failure.set(null);
    }

    private void throwIfFailing() {
        RuntimeException ex = failure.get();
        if (ex != null) {
            throw ex;
        }
    }

    public record StoredFile(byte[] bytes, String contentType) {}
}
