package com.kovan.shop.catalog.image;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.TestUsers;
import com.kovan.shop.common.domain.Permissions;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The multipart limits are enforced by the servlet container, which MockMvc does not run. A real Tomcat proves that an
 * upload over 5 MB, or a request over 6 MB, is answered with 413 IMAGE_TOO_LARGE instead of a reset connection
 * (spring.servlet.multipart.*, server.tomcat.max-swallow-size).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImageUploadLimitTest extends IntegrationTest {

    private static final int MB = 1024 * 1024;
    private static final String BOUNDARY = "----kovan-test-boundary";

    @LocalServerPort
    private int port;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private UUID productId;
    private String token;

    @BeforeEach
    void setUp() {
        productId = ImageFixtures.insertProduct(jdbc);
        token = ImageFixtures.token(jwtEncoder, clock, TestUsers.insert(jdbc), Permissions.CATALOG_WRITE);
    }

    @Test
    void uploadWithinTheLimitsWorks() throws Exception {
        HttpResponse<String> response = upload(ImageFixtures.jpegOfSize(5 * MB));

        assertThat(response.statusCode()).isEqualTo(201);
    }

    /** The file part is over max-file-size; the request is under max-request-size. */
    @Test
    void fileOverFiveMegabytesGets413() throws Exception {
        HttpResponse<String> response = upload(ImageFixtures.jpegOfSize(5 * MB + 512 * 1024));

        assertTooLarge(response);
    }

    /** The request is over max-request-size, so Tomcat refuses it before reading the parts. */
    @Test
    void requestOverSixMegabytesGets413() throws Exception {
        HttpResponse<String> response = upload(ImageFixtures.jpegOfSize(7 * MB));

        assertTooLarge(response);
    }

    private void assertTooLarge(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.headers().firstValue(HttpHeaders.CONTENT_TYPE))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/problem+json"));
        JsonNode body = json.readTree(response.body());
        assertThat(body.path("code").asString()).isEqualTo("IMAGE_TOO_LARGE");
        assertThat(ImageFixtures.imageIds(jdbc, productId)).isEmpty();
    }

    private HttpResponse<String> upload(byte[] file) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + BOUNDARY + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"bal.jpg\"\r\n"
                        + "Content-Type: image/jpeg\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/admin/products/" + productId + "/images"))
                .timeout(Duration.ofSeconds(30))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
