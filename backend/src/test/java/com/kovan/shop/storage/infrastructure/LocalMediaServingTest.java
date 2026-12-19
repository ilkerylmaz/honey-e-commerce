package com.kovan.shop.storage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The local adapter's files under /media/** (spec F2 §13): public, read only, only valid keys, never sniffed. The test
 * profile keeps the adapter's root in target/test-uploads; the files are written through the adapter bean itself
 * (InMemoryFileStorage is the @Primary FileStorage in integration tests).
 */
class LocalMediaServingTest extends IntegrationTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private LocalFileStorage storage;

    private String store(String extension) {
        String key = "products/" + UUID.randomUUID() + "/" + UUID.randomUUID() + "." + extension;
        storage.put(key, new ByteArrayInputStream(JPEG), JPEG.length, "image/jpeg");
        return key;
    }

    @Test
    void servesAStoredFileWithoutAToken() {
        String key = store("jpg");

        MvcTestResult result = mvc.get().uri("/media/" + key).exchange();

        assertThat(result)
                .hasStatusOk()
                .hasContentType(MediaType.IMAGE_JPEG)
                .hasHeader("X-Content-Type-Options", "nosniff")
                // The name is never used for another file (spec F6 §5.2).
                .hasHeader("Cache-Control", "max-age=31536000, public, immutable")
                // Even if a browser rendered the file as a document, it could load nothing and run no script.
                .hasHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(JPEG);
        assertThat(storage.publicUrl(key)).isEqualTo("http://localhost:8080/media/" + key);
    }

    /** The type follows the extension, which the key pattern limits to the three image types. */
    @Test
    void contentTypeFollowsTheExtension() {
        assertThat(mvc.get().uri("/media/" + store("png")).exchange()).hasContentType(MediaType.IMAGE_PNG);
        assertThat(mvc.get().uri("/media/" + store("webp")).exchange()).hasContentType("image/webp");
    }

    /** Like the public catalog, a broken or expired token does not turn the request into a 401. */
    @Test
    void ignoresTheAuthorizationHeader() {
        String key = store("jpg");

        assertThat(mvc.get()
                        .uri("/media/" + key)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt")
                        .exchange())
                .hasStatusOk();
    }

    @Test
    void deletedFileIsGone() {
        String key = store("jpg");
        storage.delete(key);

        MvcTestResult result = mvc.get().uri("/media/" + key).exchange();

        assertThat(result).hasStatus(404);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    }

    /** A file in the root that is not a valid key (here a leftover temporary file) is never served. */
    @Test
    void servesOnlyValidKeys() throws Exception {
        Path stray = storage.root().resolve("products/stray.html");
        Files.createDirectories(stray.getParent());
        Files.writeString(stray, "<script>alert(1)</script>");
        Path temp = storage.root().resolve("products/.upload-1.tmp");
        Files.write(temp, JPEG);
        // A real image, but not under the products/<uuid>/<uuid> layout.
        Files.write(storage.root().resolve("a.png"), JPEG);

        assertThat(mvc.get().uri("/media/products/stray.html").exchange()).hasStatus(404);
        assertThat(mvc.get().uri("/media/products/.upload-1.tmp").exchange()).hasStatus(404);
        assertThat(mvc.get().uri("/media/a.png").exchange()).hasStatus(404);
        // A Windows device name never reaches the file system.
        assertThat(mvc.get().uri("/media/con.png").exchange()).hasStatus(404);
        assertThat(mvc.get().uri("/media/products/con/aux.png").exchange()).hasStatus(404);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/media/../application.yml",
                "/media/%2e%2e/%2e%2e/pom.xml",
                "/media/products/..%2F..%2Fpom.xml",
                "/media/..;/api/v1/admin/products",
                "/media/products/%2e%2e/x.jpg",
                "/media/products%5C..%5Cx.jpg",
                "/media/..%2Fescape.jpg",
                "/media/%2e%2e/escape.jpg",
                "/media/products/%2e%2e%2f%2e%2e%2fescape.jpg",
                "/media/..%5Cescape.jpg",
                "/media/con.png",
                "/media/a.png"
            })
    void traversalIsRejected(String path) throws Exception {
        // A tempting target right outside the root: a valid image name one level up.
        Path outside = storage.root().getParent().resolve("escape.jpg");
        Files.write(outside, JPEG);

        MvcTestResult result = mvc.get().uri(URI.create(path)).exchange();

        assertThat(result.getResponse().getStatus()).as(path).isIn(400, 401, 404);
        assertThat(result.getResponse().getContentAsByteArray()).isNotEqualTo(JPEG);
    }

    /**
     * Read only: other methods are denied by the catch-all rule, and like any path outside /api they answer as if they
     * did not exist (api-conventions).
     */
    @Test
    void writingIsNotPossible() {
        String key = store("jpg");

        assertThat(mvc.post().uri("/media/" + key).exchange()).hasStatus(404);
        assertThat(mvc.put().uri("/media/" + key).exchange()).hasStatus(404);
        assertThat(mvc.delete().uri("/media/" + key).exchange()).hasStatus(404);
        assertThat(mvc.get().uri("/media/" + key).exchange()).hasStatusOk();
    }
}
