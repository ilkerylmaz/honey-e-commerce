package com.kovan.shop.storage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.kovan.shop.storage.FileStorageException;
import java.io.ByteArrayInputStream;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Supabase Storage REST calls, against a mock server (no network). */
class SupabaseFileStorageTest {

    private static final String URL = "https://project.supabase.example";
    private static final String SERVICE_KEY = "service-role-key";
    private static final String KEY =
            "products/0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10/5d3f2c1b-1111-4222-8333-944455556666.png";
    private static final String OBJECT = URL + "/storage/v1/object/product-images/" + KEY;
    private static final byte[] BYTES = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2};

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final SupabaseFileStorage storage = new SupabaseFileStorage(properties(URL + "/"), builder);

    private static SupabaseStorageProperties properties(String url) {
        return new SupabaseStorageProperties(
                url, "product-images", SERVICE_KEY, Duration.ofSeconds(5), Duration.ofSeconds(30));
    }

    @Test
    void uploadPostsTheBytesWithTheServiceKey() {
        server.expect(requestTo(OBJECT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + SERVICE_KEY))
                .andExpect(header("apikey", SERVICE_KEY))
                .andExpect(header(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE))
                .andExpect(header(HttpHeaders.CONTENT_LENGTH, String.valueOf(BYTES.length)))
                .andExpect(header("x-upsert", "false"))
                .andExpect(content().bytes(BYTES))
                .andRespond(withSuccess("{\"Key\":\"product-images/" + KEY + "\"}", MediaType.APPLICATION_JSON));

        storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length, MediaType.IMAGE_PNG_VALUE);

        server.verify();
    }

    @Test
    void refusedUploadFailsWithoutLeakingTheKey() {
        server.expect(requestTo(OBJECT))
                .andRespond(
                        withBadRequest()
                                .contentType(MediaType.APPLICATION_JSON)
                                .body(
                                        "{\"statusCode\":\"409\",\"error\":\"Duplicate\",\"message\":\"The resource already exists\"}"));

        assertThatThrownBy(() -> storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length, "image/png"))
                .isInstanceOf(FileStorageException.class)
                .hasMessageContaining(KEY)
                .hasMessageContaining("400")
                .hasMessageNotContaining(SERVICE_KEY)
                // The response body stays out of the exception, also as a cause.
                .hasNoCause()
                .hasMessageNotContaining("already exists");
    }

    @Test
    void unreachableServerIsAStorageFailure() {
        server.expect(requestTo(OBJECT)).andRespond(withException(new SocketTimeoutException("timed out")));

        assertThatThrownBy(() -> storage.put(KEY, new ByteArrayInputStream(BYTES), BYTES.length, "image/png"))
                .isInstanceOf(FileStorageException.class)
                .hasMessageNotContaining(SERVICE_KEY);
    }

    @Test
    void deleteSendsDelete() {
        server.expect(requestTo(OBJECT))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + SERVICE_KEY))
                .andExpect(header("apikey", SERVICE_KEY))
                .andRespond(withSuccess("{\"message\":\"Successfully deleted\"}", MediaType.APPLICATION_JSON));

        storage.delete(KEY);

        server.verify();
    }

    @Test
    void deletingAMissingObjectIsNotAnError() {
        server.expect(requestTo(OBJECT)).andRespond(withResourceNotFound());
        // Supabase's default error mode reports "not found" as 400 with the real status in the body.
        server.expect(requestTo(OBJECT))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"statusCode\":\"404\",\"error\":\"not_found\",\"message\":\"Object not found\"}"));

        storage.delete(KEY);
        storage.delete(KEY);

        server.verify();
    }

    @Test
    void otherDeleteErrorsFail() {
        server.expect(requestTo(OBJECT)).andRespond(withServerError());
        server.expect(requestTo(OBJECT)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(requestTo(OBJECT))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"statusCode\":\"403\",\"error\":\"Unauthorized\"}"));

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> storage.delete(KEY))
                    .isInstanceOf(FileStorageException.class)
                    .hasNoCause()
                    .hasMessageContaining(KEY)
                    .hasMessageNotContaining("Unauthorized");
        }
        server.verify();
    }

    @Test
    void invalidKeysNeverReachTheServer() {
        for (String key : new String[] {"../x.png", "products/a.png?x=1", "products/a%2F.png", "products/a.svg"}) {
            assertThatThrownBy(() -> storage.put(key, new ByteArrayInputStream(BYTES), BYTES.length, "image/png"))
                    .isInstanceOf(FileStorageException.class);
            assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(FileStorageException.class);
        }
        server.verify();
    }

    @Test
    void publicUrlPointsAtThePublicBucket() {
        assertThat(storage.publicUrl(KEY)).isEqualTo(URL + "/storage/v1/object/public/product-images/" + KEY);
    }

    @Test
    void propertiesNeverPrintTheServiceKey() {
        assertThat(properties(URL).toString()).doesNotContain(SERVICE_KEY).contains("***");
    }
}
