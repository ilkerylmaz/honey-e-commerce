package com.kovan.shop.storage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.storage.FileStorageException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalFileStorageTest {

    private static final String KEY =
            "products/0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10/5d3f2c1b-1111-4222-8333-944455556666.jpg";
    private static final byte[] BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};

    /** Owned by the test, so a key that escaped the root would land here, not in the system temp folder. */
    @TempDir
    Path sandbox;

    private Path root;

    @BeforeEach
    void createRoot() throws IOException {
        root = Files.createDirectory(sandbox.resolve("root"));
    }

    private LocalFileStorage storage() {
        return new LocalFileStorage(new LocalStorageProperties(root.toString(), "http://localhost:8080/media/"));
    }

    @Test
    void storesUnderTheRootAndDeletes() throws IOException {
        LocalFileStorage storage = storage();

        storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length, "image/jpeg");

        Path file = root.resolve(KEY);
        assertThat(file).exists().hasBinaryContent(BYTES);
        // Only the file: the temporary file was moved into place.
        try (Stream<Path> siblings = Files.list(file.getParent())) {
            assertThat(siblings).containsExactly(file);
        }

        storage.delete(KEY);
        assertThat(file).doesNotExist();
        // A missing file is not an error.
        storage.delete(KEY);
    }

    @Test
    void publicUrlIsTheBaseUrlAndTheKey() {
        assertThat(storage().publicUrl(KEY)).isEqualTo("http://localhost:8080/media/" + KEY);
    }

    @Test
    void rejectsAWrongLengthAndLeavesNothingBehind() throws IOException {
        LocalFileStorage storage = storage();

        assertThatThrownBy(() -> storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length + 1, "image/jpeg"))
                .isInstanceOf(FileStorageException.class);

        try (Stream<Path> files = Files.walk(root)) {
            assertThat(files.filter(Files::isRegularFile)).isEmpty();
        }
    }

    @Test
    void neverOverwritesAFile() {
        LocalFileStorage storage = storage();
        storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length, "image/jpeg");

        assertThatThrownBy(() -> storage.put(KEY, new ByteArrayInputStream(new byte[] {9}), 1, "image/jpeg"))
                .isInstanceOf(FileStorageException.class);
        assertThat(root.resolve(KEY)).hasBinaryContent(BYTES);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "../outside.jpg",
                "products/../../outside.jpg",
                "products/..\\outside.jpg",
                "/etc/passwd.jpg",
                "products//a.jpg",
                "products/a.jpg/",
                "products/%2e%2e/a.jpg",
                "products/a.svg",
                "products/a.html",
                "products/a.jpg.html",
                "products/a",
                "Products/A.JPG",
                "products/.upload-1.tmp",
                "C:/windows/a.jpg",
                "con.png",
                "a.png",
                "products/con/aux.png",
                "products/0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10/a.png",
                "products/0B6C1C1E-9D43-4B55-9A51-0F4D1C2B7A10/5d3f2c1b-1111-4222-8333-944455556666.png",
                "products/0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10/5d3f2c1b-1111-4222-8333-944455556666.jpg/x",
                "other/0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10/5d3f2c1b-1111-4222-8333-944455556666.jpg",
                ""
            })
    void rejectsKeysThatCouldEscapeOrAreNotImages(String key) throws IOException {
        LocalFileStorage storage = storage();

        assertThat(storage.accepts(key)).isFalse();
        assertThatThrownBy(() -> storage.put(key, new ByteArrayInputStream(BYTES), BYTES.length, "image/jpeg"))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("Invalid storage key");
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(FileStorageException.class);
        try (Stream<Path> files = Files.walk(sandbox, 3)) {
            assertThat(files.filter(path -> path.getFileName().toString().startsWith("outside")))
                    .isEmpty();
        }
    }

    @Test
    void acceptsTheCatalogKeyLayout() {
        assertThat(storage().accepts(KEY)).isTrue();
        assertThat(storage().accepts(KEY.replace(".jpg", ".png"))).isTrue();
        assertThat(storage().accepts(KEY.replace(".jpg", ".webp"))).isTrue();
    }
}
