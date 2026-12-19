package com.kovan.shop.catalog.image;

import static com.kovan.shop.catalog.image.ImageFixtures.imageIds;
import static com.kovan.shop.catalog.image.ImageFixtures.insertProduct;
import static com.kovan.shop.catalog.image.ImageFixtures.productVersion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.TestUsers;
import com.kovan.shop.catalog.CatalogAdminAction;
import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.storage.FileStorageException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The image endpoints (spec F2 §6, §6.1, criteria 22 and 23): upload checks, positions, deletion, the files behind the
 * rows, and the admin events. 401 and 403 for every endpoint are in CatalogAccessTest.
 */
@RecordApplicationEvents
class ProductImageApiTest extends IntegrationTest {

    private static final String ADMIN = "/api/v1/admin";
    private static final String KEY_PATTERN =
            "products/%s/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.%s";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private MutableClock clock;

    @Autowired
    private InMemoryFileStorage files;

    @Autowired
    private JsonMapper json;

    @Autowired
    private ApplicationEvents events;

    private final UUID adminId = UUID.randomUUID();
    private UUID productId;
    private String token;

    @BeforeEach
    void setUp() {
        productId = insertProduct(jdbc);
        TestUsers.insertAdmin(jdbc, adminId);
        token = ImageFixtures.token(jwtEncoder, clock, adminId, Permissions.CATALOG_WRITE);
    }

    @AfterEach
    void recoverStorage() {
        files.recover();
    }

    // --- upload ---

    @Test
    void uploadStoresTheFileUnderAGeneratedKey() {
        MvcTestResult result =
                upload(productId, file("Bal Kavanozu (1).JPG", "image/png", ImageFixtures.jpeg()), "  Kavanoz  ");

        assertThat(result).hasStatus(201);
        JsonNode body = body(result);
        UUID imageId = UUID.fromString(body.path("id").asString());
        assertThat(result).hasHeader(HttpHeaders.LOCATION, ADMIN + "/images/" + imageId);
        assertThat(body.path("sortOrder").asInt()).isZero();
        assertThat(body.path("altText").asString()).isEqualTo("Kavanoz");

        String key = storageKey(imageId);
        // The type comes from the bytes (JPEG), not from the name or the claimed Content-Type (PNG).
        assertThat(key).matches(KEY_PATTERN.formatted(productId, "jpg"));
        assertThat(key).doesNotContainIgnoringCase("bal").doesNotContainIgnoringCase("kavanoz");
        assertThat(body.path("url").asString()).isEqualTo(InMemoryFileStorage.BASE_URL + key);
        assertThat(files.get(key)).hasValueSatisfying(stored -> {
            assertThat(stored.bytes()).isEqualTo(ImageFixtures.jpeg());
            assertThat(stored.contentType()).isEqualTo("image/jpeg");
        });
    }

    @Test
    void pngAndWebpAreAccepted() {
        MvcTestResult png = upload(productId, file("a.bin", "application/octet-stream", ImageFixtures.png()), null);
        MvcTestResult webp = upload(productId, file("b", null, ImageFixtures.webp()), null);

        assertThat(png).hasStatus(201);
        assertThat(webp).hasStatus(201);
        assertThat(storageKey(id(png))).matches(KEY_PATTERN.formatted(productId, "png"));
        assertThat(storageKey(id(webp))).matches(KEY_PATTERN.formatted(productId, "webp"));
        assertThat(files.get(storageKey(id(webp))).orElseThrow().contentType()).isEqualTo("image/webp");
        // Appended in upload order; no alt text.
        assertThat(body(png).path("sortOrder").asInt()).isZero();
        assertThat(body(webp).path("sortOrder").asInt()).isEqualTo(1);
        assertThat(body(png).path("altText").isNull()).isTrue();
    }

    /** Criterion 22: a .jpg that is really a PDF, an HTML page or an SVG is refused whatever it claims. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "%PDF-1.7\n1 0 obj",
                "<!DOCTYPE html><html><script>alert(1)</script></html>",
                "<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>",
                "GIF89a.....",
            })
    void spoofedFilesAreRefused(String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        assertProblem(
                upload(productId, file("bal.jpg", MediaType.IMAGE_JPEG_VALUE, bytes), null),
                415,
                "IMAGE_UNSUPPORTED_TYPE");
        assertProblem(upload(productId, file("bal.svg", "image/svg+xml", bytes), null), 415, "IMAGE_UNSUPPORTED_TYPE");
        assertThat(imageIds(jdbc, productId)).isEmpty();
        assertThat(files.keys()).noneMatch(key -> key.startsWith("products/" + productId));
    }

    @Test
    void emptyFileIsAValidationError() {
        MvcTestResult result = upload(productId, file("bal.jpg", "image/jpeg", new byte[0]), null);

        assertFieldError(result, "file", "NotEmpty");
    }

    /** MockMvc does not enforce the multipart limits, so this is the service's own check (ImageUploadLimitTest). */
    @Test
    void fileOverFiveMegabytesIsTooLarge() {
        int limit = 5 * 1024 * 1024;

        assertProblem(
                upload(productId, file("big.jpg", "image/jpeg", ImageFixtures.jpegOfSize(limit + 1)), null),
                413,
                "IMAGE_TOO_LARGE");
        assertThat(imageIds(jdbc, productId)).isEmpty();
        assertThat(upload(productId, file("max.jpg", "image/jpeg", ImageFixtures.jpegOfSize(limit)), null))
                .hasStatus(201);
    }

    /** Criterion 22: eight images are the limit. */
    @Test
    void ninthImageIsRefused() {
        for (int i = 0; i < 8; i++) {
            assertThat(upload(productId, file("i.png", "image/png", ImageFixtures.png()), null))
                    .hasStatus(201);
        }
        int stored = files.keys().size();

        assertProblem(
                upload(productId, file("i.png", "image/png", ImageFixtures.png()), null), 409, "IMAGE_LIMIT_REACHED");
        assertThat(imageIds(jdbc, productId)).hasSize(8);
        assertThat(files.keys()).hasSize(stored);
    }

    @Test
    void unknownProductIsNotFound() {
        assertProblem(
                upload(UUID.randomUUID(), file("a.png", "image/png", ImageFixtures.png()), null),
                404,
                "RESOURCE_NOT_FOUND");
    }

    /** Images are edited on their own; they must not make the admin's product form stale (409 on the next save). */
    @Test
    void imageWritesLeaveTheProductVersionAlone() {
        long version = productVersion(jdbc, productId);
        UUID first = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        UUID second = id(upload(productId, file("b.png", "image/png", ImageFixtures.png()), null));
        assertThat(reorder(productId, second, first)).hasStatusOk();
        assertThat(patch(first, "{\"altText\":\"x\"}")).hasStatusOk();
        assertThat(delete(first)).hasStatus(204);

        assertThat(productVersion(jdbc, productId)).isEqualTo(version);
    }

    @Test
    void failedStoreLeavesNoRow() {
        files.failWith(new FileStorageException("disk full"));

        assertProblem(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null), 500, "INTERNAL_ERROR");
        assertThat(imageIds(jdbc, productId)).isEmpty();
    }

    @Test
    void uploadPublishesAnEvent() {
        UUID imageId = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), "Kavanoz"));

        CatalogAdminAction event = event(imageId, Action.IMAGE_ADDED);
        assertThat(event.actorUserId()).isEqualTo(adminId);
        assertThat(event.entityType()).isEqualTo(EntityType.IMAGE);
        assertThat(event.before()).isEmpty();
        assertThat(event.after())
                .containsEntry("productId", productId.toString())
                .containsEntry("storageKey", storageKey(imageId))
                .containsEntry("sortOrder", 0)
                .containsEntry("altText", "Kavanoz");
    }

    // --- reorder ---

    /** Criterion 23: the new first image is the cover. */
    @Test
    void reorderMovesTheCover() {
        UUID a = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        UUID b = id(upload(productId, file("b.png", "image/png", ImageFixtures.png()), null));
        UUID c = id(upload(productId, file("c.png", "image/png", ImageFixtures.png()), null));

        MvcTestResult result = reorder(productId, c, a, b);

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .extractingPath("$[*].id")
                .asArray()
                .containsExactly(c.toString(), a.toString(), b.toString());
        assertThat(result).bodyJson().extractingPath("$[*].sortOrder").asArray().containsExactly(0, 1, 2);
        assertThat(imageIds(jdbc, productId)).containsExactly(c, a, b);

        CatalogAdminAction event = event(productId, Action.IMAGE_REORDERED);
        assertThat(event.entityType()).isEqualTo(EntityType.PRODUCT);
        assertThat(event.before()).containsEntry("imageIds", List.of(a.toString(), b.toString(), c.toString()));
        assertThat(event.after()).containsEntry("imageIds", List.of(c.toString(), a.toString(), b.toString()));
    }

    /** Criterion 23: the request must name exactly the product's images. */
    @Test
    void reorderNeedsExactlyTheProductsImages() {
        UUID a = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        UUID b = id(upload(productId, file("b.png", "image/png", ImageFixtures.png()), null));
        UUID otherProduct = insertProduct(jdbc);
        UUID foreign = id(upload(otherProduct, file("c.png", "image/png", ImageFixtures.png()), null));

        assertFieldError(reorder(productId, b), "imageIds", "IMAGE_ORDER_MISMATCH");
        assertFieldError(reorder(productId, b, a, foreign), "imageIds", "IMAGE_ORDER_MISMATCH");
        assertFieldError(reorder(productId, b, foreign), "imageIds", "IMAGE_ORDER_MISMATCH");
        assertFieldError(reorder(productId, b, a, a), "imageIds", "IMAGE_ORDER_MISMATCH");
        assertFieldError(reorder(productId, b, UUID.randomUUID()), "imageIds", "IMAGE_ORDER_MISMATCH");
        assertFieldError(reorder(productId), "imageIds", "NotEmpty");
        assertThat(imageIds(jdbc, productId)).containsExactly(a, b);
    }

    @Test
    void reorderOfAnUnknownProductIsNotFound() {
        assertProblem(reorder(UUID.randomUUID(), UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
    }

    // --- alt text ---

    @Test
    void altTextCanBeChangedAndCleared() {
        UUID imageId = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), "Eski"));

        MvcTestResult changed = patch(imageId, "{\"altText\":\"  Yeni  \"}");
        assertThat(changed).hasStatusOk();
        assertThat(changed).bodyJson().extractingPath("$.altText").isEqualTo("Yeni");
        CatalogAdminAction event = event(imageId, Action.IMAGE_UPDATED);
        assertThat(event.before()).isEqualTo(Map.of("altText", "Eski"));
        assertThat(event.after()).isEqualTo(Map.of("altText", "Yeni"));

        MvcTestResult cleared = patch(imageId, "{\"altText\":\"  \"}");
        assertThat(cleared).hasStatusOk();
        assertThat(body(cleared).path("altText").isNull()).isTrue();
        assertThat(jdbc.sql("SELECT alt_text FROM shop.product_images WHERE id = :id")
                        .param("id", imageId)
                        .query(String.class)
                        .list())
                .containsExactly((String) null);
    }

    @Test
    void altTextIsLimited() {
        UUID imageId = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));

        assertFieldError(patch(imageId, "{\"altText\":\"" + "x".repeat(201) + "\"}"), "altText", "Size");
        assertFieldError(
                upload(productId, file("b.png", "image/png", ImageFixtures.png()), "x".repeat(201)), "altText", "Size");
    }

    /** Upload and PATCH trim the alt text the same way; surrounding spaces are not stored. */
    @Test
    void uploadTrimsTheAltText() {
        String text = "x".repeat(195);

        MvcTestResult result = upload(productId, file("a.png", "image/png", ImageFixtures.png()), "  " + text + "  ");

        assertThat(result).hasStatus(201);
        assertThat(body(result).path("altText").asString()).isEqualTo(text);
        assertThat(upload(productId, file("b.png", "image/png", ImageFixtures.png()), "   "))
                .bodyJson()
                .extractingPath("$.altText")
                .isNull();
    }

    @Test
    void unknownImageIsNotFound() {
        assertProblem(patch(UUID.randomUUID(), "{\"altText\":\"x\"}"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(delete(UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
    }

    // --- delete ---

    @Test
    void deleteRemovesRowAndFileAndClosesTheGap() {
        UUID a = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        UUID b = id(upload(productId, file("b.png", "image/png", ImageFixtures.png()), null));
        UUID c = id(upload(productId, file("c.png", "image/png", ImageFixtures.png()), null));
        String keyOfA = storageKey(a);

        assertThat(delete(a)).hasStatus(204);

        assertThat(imageIds(jdbc, productId)).containsExactly(b, c);
        assertThat(files.contains(keyOfA)).isFalse();
        assertThat(files.contains(storageKey(b))).isTrue();
        CatalogAdminAction event = event(a, Action.IMAGE_DELETED);
        assertThat(event.before())
                .containsEntry("storageKey", keyOfA)
                .containsEntry("productId", productId.toString())
                .containsEntry("sortOrder", 0);
        assertThat(event.after()).isEmpty();

        // The freed place is used again.
        UUID d = id(upload(productId, file("d.png", "image/png", ImageFixtures.png()), null));
        assertThat(imageIds(jdbc, productId)).containsExactly(b, c, d);
        assertThat(delete(a)).hasStatus(404);
    }

    @Test
    void deletingTheLastOneWorks() {
        UUID a = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        UUID b = id(upload(productId, file("b.png", "image/png", ImageFixtures.png()), null));

        assertThat(delete(b)).hasStatus(204);
        assertThat(imageIds(jdbc, productId)).containsExactly(a);
    }

    /** The access token still has the permission, the account has not: a deleted file does not come back. */
    @Test
    void anOldTokenDeletesNothing() {
        UUID image = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        String key = storageKey(image);

        TestUsers.removeRoles(jdbc, adminId);
        assertProblem(delete(image), 403, "AUTH_ACCESS_DENIED");
        TestUsers.ban(jdbc, adminId);
        assertProblem(delete(image), 403, "AUTH_ACCOUNT_DISABLED");

        assertThat(imageIds(jdbc, productId)).containsExactly(image);
        assertThat(files.contains(key)).isTrue();
    }

    /** Spec §6: if the file cannot be deleted the row stays deleted (204); the key is logged at WARN for cleanup. */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void rowIsDeletedEvenIfTheFileIsNot(CapturedOutput output) {
        UUID a = id(upload(productId, file("a.png", "image/png", ImageFixtures.png()), null));
        String key = storageKey(a);
        files.failWith(new FileStorageException("storage down"));

        assertThat(delete(a)).hasStatus(204);

        files.recover();
        assertThat(imageIds(jdbc, productId)).isEmpty();
        assertThat(files.contains(key)).isTrue();
        // Plain or ECS JSON log lines, depending on which tests configured logging before: look at the line itself.
        String message = "Image file " + key + " could not be deleted after its row was deleted";
        assertThat(output.getOut().lines().filter(line -> line.contains(message)))
                .singleElement(org.assertj.core.api.InstanceOfAssertFactories.STRING)
                .contains("WARN");
    }

    // --- helpers ---

    private static MockMultipartFile file(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", name, contentType, bytes);
    }

    private MvcTestResult upload(UUID product, MockMultipartFile file, String altText) {
        var request = mvc.post()
                .uri(ADMIN + "/products/" + product + "/images")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .multipart()
                .file(file);
        if (altText != null) {
            request.file(new MockMultipartFile(
                    "altText", "", MediaType.TEXT_PLAIN_VALUE, altText.getBytes(StandardCharsets.UTF_8)));
        }
        return request.exchange();
    }

    private MvcTestResult reorder(UUID product, UUID... ids) {
        List<String> quoted = new ArrayList<>();
        for (UUID id : ids) {
            quoted.add("\"" + id + "\"");
        }
        return mvc.put()
                .uri(ADMIN + "/products/" + product + "/images/order")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageIds\":[" + String.join(",", quoted) + "]}")
                .exchange();
    }

    private MvcTestResult patch(UUID imageId, String body) {
        return mvc.patch()
                .uri(ADMIN + "/images/" + imageId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private MvcTestResult delete(UUID imageId) {
        return mvc.delete()
                .uri(ADMIN + "/images/" + imageId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private UUID id(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return UUID.fromString(body(result).path("id").asString());
    }

    private String storageKey(UUID imageId) {
        return jdbc.sql("SELECT storage_key FROM shop.product_images WHERE id = :id")
                .param("id", imageId)
                .query(String.class)
                .single();
    }

    private CatalogAdminAction event(UUID entityId, Action action) {
        return events.stream(CatalogAdminAction.class)
                .filter(e -> e.entityId().equals(entityId) && e.action() == action)
                .reduce((first, second) -> {
                    throw new AssertionError("More than one " + action + " event for " + entityId);
                })
                .orElseThrow(() -> new AssertionError("No " + action + " event for " + entityId));
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    private static void assertFieldError(MvcTestResult result, String field, String code) {
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple(field, code));
    }
}
