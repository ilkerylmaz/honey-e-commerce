package com.kovan.shop.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.payment.LogRecorder;
import com.kovan.shop.payment.domain.CardDetails;
import com.kovan.shop.payment.domain.SensitiveText;
import com.kovan.shop.payment.infrastructure.IyzicoClient.NoAnswerException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The real HTTP client against a local server: timeouts, no second try, nothing in the logs. */
class IyzicoClientTest {

    private static final String NUMBER = "374427000000003";
    private static final String CVC = "7391";
    private static final String YEAR = "2087";

    private final AtomicInteger requests = new AtomicInteger();
    private final CountDownLatch over = new CountDownLatch(1);
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private volatile String received;
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(threads);
        server.start();
    }

    @AfterEach
    void stopServer() {
        over.countDown();
        server.stop(0);
        threads.shutdownNow();
    }

    private void on(String path, HttpHandler handler) {
        server.createContext(path, exchange -> {
            requests.incrementAndGet();
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            handler.handle(exchange);
        });
    }

    private IyzicoClient client(Duration readTimeout) {
        return new IyzicoClient(
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "api-key",
                "very-secret-key",
                PaymentConfig.Iyzico.restClient(Duration.ofSeconds(5), readTimeout));
    }

    private static Object card() {
        return IyzicoRequests.PaymentCard.of(new CardDetails(
                "Ada",
                SensitiveText.of(NUMBER),
                SensitiveText.of("12"),
                SensitiveText.of(YEAR),
                SensitiveText.of(CVC)));
    }

    @Test
    void aSilentServerIsGivenUpAndNotAskedAgain() {
        on("/silent", exchange -> await());

        assertThatThrownBy(() -> client(Duration.ofMillis(300)).post("/silent", card()))
                .isInstanceOf(NoAnswerException.class)
                .hasMessageStartingWith("no answer (")
                .hasNoCause();
        assertThat(requests).hasValue(1);
    }

    @Test
    void anAnswerThatStopsHalfwayIsNone() {
        on("/half", exchange -> {
            exchange.sendResponseHeaders(200, 1000);
            exchange.getResponseBody().write("{\"status\":".getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody().flush();
            await();
        });

        assertThatThrownBy(() -> client(Duration.ofMillis(300)).post("/half", card()))
                .isInstanceOf(NoAnswerException.class);
        assertThat(requests).hasValue(1);
    }

    /** iyzico answers the way Spring asks for compression with 200 and an empty body (seen in the sandbox). */
    @Test
    void compressionIsNotAskedFor() throws Exception {
        AtomicReference<Boolean> asked = new AtomicReference<>();
        on("/ok", exchange -> {
            asked.set(exchange.getRequestHeaders().containsKey("Accept-Encoding"));
            respond(exchange, 200, "{\"status\":\"success\"}");
        });

        client(Duration.ofSeconds(5)).post("/ok", card());

        assertThat(asked).hasValue(false);
    }

    /** Another address must never get the card. */
    @Test
    void redirectsAreNotFollowed() {
        on("/target", exchange -> respond(exchange, 200, "{\"status\":\"success\"}"));
        on("/moved", exchange -> {
            exchange.getResponseHeaders().add("Location", "/target");
            respond(exchange, 307, "");
        });

        assertThatThrownBy(() -> client(Duration.ofSeconds(5)).post("/moved", card()))
                .isInstanceOf(NoAnswerException.class)
                .hasMessage("unreadable answer, HTTP 307");
        assertThat(requests).hasValue(1);
    }

    @Test
    void nobodyThereIsNoAnswer() {
        server.stop(0);

        assertThatThrownBy(() -> client(Duration.ofSeconds(5)).post("/", card()))
                .isInstanceOf(NoAnswerException.class);
    }

    /** Acceptance criterion 20 for the way to iyzico: the card arrives there and in no log, whatever the answer is. */
    @Test
    void theCardIsSentButNeverLogged() throws Exception {
        on("/ok", exchange -> respond(exchange, 200, "{\"status\":\"success\",\"paymentId\":\"77\"}"));
        on("/bad", exchange -> respond(exchange, 400, "{\"status\":\"failure\",\"errorMessage\":\"" + NUMBER + "\"}"));
        on("/odd", exchange -> respond(exchange, 200, "no json: " + NUMBER));
        on("/down", exchange -> respond(exchange, 503, NUMBER));

        try (LogRecorder log = new LogRecorder()) {
            IyzicoClient client = client(Duration.ofSeconds(5));

            assertThat(client.post("/ok", card()).paymentId()).isEqualTo("77");
            assertThat(received).contains(NUMBER, YEAR, CVC);
            assertThat(client.post("/bad", card()).toString()).doesNotContain(NUMBER);
            for (String path : List.of("/odd", "/down")) {
                assertThatThrownBy(() -> client.post(path, card()))
                        .isInstanceOf(NoAnswerException.class)
                        .hasMessageNotContaining(NUMBER)
                        .hasNoCause();
            }
            assertThat(log.lines())
                    .as("TRACE was on")
                    .anyMatch(line -> line.startsWith("org.springframework.web.client"));
            for (String secret : List.of(NUMBER, YEAR, CVC, "very-secret-key")) {
                assertThat(log.lines().stream()
                                .filter(line -> line.contains(secret))
                                .map(line -> line.split(" ")[0]))
                        .as("loggers that wrote a secret")
                        .isEmpty();
            }
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private void await() {
        try {
            over.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
