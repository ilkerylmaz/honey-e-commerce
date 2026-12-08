package com.kovan.shop.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.kovan.shop.IntegrationTest;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Real SMTP: the application's own JavaMailSender delivers to Mailpit (the image of docker-compose.yml), and Mailpit's
 * HTTP API shows the mail with its Turkish characters intact in subject, sender name, text and HTML.
 */
@TestPropertySource(properties = "test.mail.record=false")
class MailpitDeliveryTest extends IntegrationTest {

    /** Keep the tag in sync with docker-compose.yml. */
    static final GenericContainer<?> MAILPIT =
            new GenericContainer<>("axllent/mailpit:v1.34.1").withExposedPorts(1025, 8025);

    static {
        MAILPIT.start();
    }

    @DynamicPropertySource
    static void smtp(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
        registry.add("app.mail.from", () -> "Kovan Arı Ürünleri <no-reply@kovan.local>");
    }

    private final HttpClient http = HttpClient.newHttpClient();

    @Autowired
    private NotificationApi notifications;

    @Autowired
    private JavaMailSender sender;

    @Autowired
    private JsonMapper json;

    @Test
    void passwordResetMailArrivesOverSmtpWithTurkishCharacters() throws Exception {
        assertThat(sender).isInstanceOf(JavaMailSenderImpl.class);
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String link = "http://localhost:5173/sifre-sifirla?token=" + "A".repeat(43);

        notifications.sendPasswordReset(new MailRecipient(email, "Çağrı İğneci"), link, Duration.ofHours(1));

        String id = await().atMost(Duration.ofSeconds(20)).until(() -> messageId(email), found -> found != null);
        JsonNode message = get("/api/v1/message/" + id);
        assertThat(message.get("Subject").asString()).isEqualTo("Şifre sıfırlama isteği");
        assertThat(message.get("From").get("Name").asString()).isEqualTo("Kovan Arı Ürünleri");
        assertThat(message.get("From").get("Address").asString()).isEqualTo("no-reply@kovan.local");
        assertThat(message.get("To").get(0).get("Address").asString()).isEqualTo(email);
        assertThat(message.get("Text").asString())
                .contains("Merhaba Çağrı İğneci,")
                .contains("Kovan hesabınız için şifre sıfırlama isteği aldık.")
                .contains("1 saat")
                .contains(link);
        assertThat(message.get("HTML").asString())
                .contains("Merhaba Çağrı İğneci,")
                .contains("Yeni şifre belirle")
                .contains("href=\"" + link + "\"");
    }

    private String messageId(String email) throws IOException, InterruptedException {
        JsonNode result = get("/api/v1/search?query=" + URLEncoder.encode("to:" + email, StandardCharsets.UTF_8));
        JsonNode messages = result.get("messages");
        return messages == null || messages.isEmpty()
                ? null
                : messages.get(0).get("ID").asString();
    }

    private JsonNode get(String path) throws IOException, InterruptedException {
        URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
        HttpResponse<String> response = http.send(
                HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        return json.readTree(response.body());
    }
}
