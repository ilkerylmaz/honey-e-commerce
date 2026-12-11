package com.kovan.shop.storage.infrastructure;

import com.kovan.shop.storage.FileStorage;
import com.kovan.shop.storage.FileStorageException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

/**
 * Files on the local disk, for development (local and dev profiles). They are served by the backend under
 * {@code /media/**} (see StorageConfig) and their URL is {@code <public-base-url>/<key>}.
 *
 * <p>Every key is checked twice before it touches the disk: against {@link StorageKeys}, and the resolved, normalized
 * path must lie under the root. A file is written to a temporary file next to its target and moved into place, so a
 * half-written file is never served.
 */
public final class LocalFileStorage implements FileStorage {

    private final Path root;
    private final String publicBaseUrl;

    LocalFileStorage(LocalStorageProperties properties) {
        this.root = Path.of(properties.root()).toAbsolutePath().normalize();
        this.publicBaseUrl = properties.publicBaseUrl();
    }

    @Override
    public void put(String key, InputStream content, long contentLength, String contentType) {
        Objects.requireNonNull(content, "content");
        Path target = resolve(key);
        Path temp = null;
        try {
            Files.createDirectories(target.getParent());
            if (Files.exists(target)) {
                throw new FileStorageException("A file already exists under " + key);
            }
            // A dot file with another extension: never a valid key, so never served.
            temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            long written = Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
            if (written != contentLength) {
                throw new FileStorageException(
                        "Expected " + contentLength + " bytes for " + key + " but got " + written);
            }
            move(temp, target);
            temp = null;
        } catch (IOException ex) {
            throw new FileStorageException("Could not store " + key, ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            throw new FileStorageException("Could not delete " + key, ex);
        }
    }

    @Override
    public String publicUrl(String key) {
        return publicBaseUrl + "/" + key;
    }

    /** The folder the files live in, absolute and normalized; {@code /media/**} is served from here. */
    Path root() {
        return root;
    }

    /** Whether {@code key} may be stored or served: a valid key whose path stays under the root. */
    boolean accepts(String key) {
        return StorageKeys.isValid(key) && root.resolve(key).normalize().startsWith(root);
    }

    private Path resolve(String key) {
        StorageKeys.require(key);
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new FileStorageException("Invalid storage key");
        }
        return path;
    }

    private static void move(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, target);
        }
    }

    private static void deleteQuietly(Path temp) {
        if (temp == null) {
            return;
        }
        try {
            Files.deleteIfExists(temp);
        } catch (IOException ignored) {
            // Only a leftover temporary file; it is never served.
        }
    }
}
