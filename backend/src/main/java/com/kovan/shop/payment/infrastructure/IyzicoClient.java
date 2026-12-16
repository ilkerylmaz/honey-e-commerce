package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.domain.SensitiveText;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * Sends signed requests to iyzico (https://docs.iyzico.com, "HMACSHA256 Auth"). Never tries again by itself. The body is
 * written here and handed to the HTTP client as bytes: it has to be signed exactly as it is sent, and nothing on the way
 * can print it.
 */
final class IyzicoClient {

    static final String RANDOM_HEADER = "x-iyzi-rnd";

    private static final int SERVER_ERROR = 500;

    /** iyzico gave no usable answer, so nobody knows what it did. The message has no card data. */
    static final class NoAnswerException extends Exception {

        private static final long serialVersionUID = 1L;

        NoAnswerException(String reason) {
            super(reason);
        }
    }

    /** The only one that writes card data. */
    private static final class CardDataSerializer extends ValueSerializer<SensitiveText> {

        @Override
        public void serialize(SensitiveText value, JsonGenerator json, SerializationContext context) {
            json.writeString(value.reveal());
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder()
            .addModule(new SimpleModule().addSerializer(SensitiveText.class, new CardDataSerializer()))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private record Answer(int status, byte[] body) {}

    private final String baseUrl;
    private final String apiKey;
    private final String secretKey;
    private final RestClient client;
    private final SecureRandom random = new SecureRandom();

    /** @param builder supplies the HTTP client (timeouts) or, in tests, a mock server */
    IyzicoClient(String baseUrl, String apiKey, String secretKey, RestClient.Builder builder) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.secretKey = secretKey;
        this.client = builder.build();
    }

    /** @return the answer, be it a success or a failure */
    IyzicoResponse post(String path, Object request) throws NoAnswerException {
        byte[] body = JSON.writeValueAsBytes(request);
        String randomKey = randomKey();
        Answer answer;
        try {
            answer = client.post()
                    .uri(URI.create(baseUrl + path))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, authorization(randomKey, path, body))
                    .header(RANDOM_HEADER, randomKey)
                    .body(body)
                    .exchange((sent, received) -> new Answer(
                            received.getStatusCode().value(), received.getBody().readAllBytes()));
        } catch (RestClientException ex) {
            throw new NoAnswerException("no answer (" + rootCause(ex).getClass().getSimpleName() + ")");
        }
        if (answer.status() >= SERVER_ERROR) {
            throw new NoAnswerException("HTTP " + answer.status());
        }
        return read(answer);
    }

    /** iyzico explains a refused request (4xx) in the body, like any other failure. */
    private static IyzicoResponse read(Answer answer) throws NoAnswerException {
        IyzicoResponse response;
        try {
            response = JSON.readValue(answer.body(), IyzicoResponse.class);
        } catch (JacksonException ex) {
            // Not passed on: its message quotes the answer.
            response = null;
        }
        if (response == null || response.status() == null) {
            throw new NoAnswerException("unreadable answer, HTTP " + answer.status());
        }
        return response;
    }

    private String authorization(String randomKey, String path, byte[] body) {
        String signature = HmacSha256.hex(secretKey, randomKey + path + new String(body, StandardCharsets.UTF_8));
        String credentials = "apiKey:" + apiKey + "&randomKey:" + randomKey + "&signature:" + signature;
        return "IYZWSv2 " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private String randomKey() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static Throwable rootCause(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
