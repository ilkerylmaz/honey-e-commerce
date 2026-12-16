package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.OrderingApiTest;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.application.ThreeDsSimulator;
import com.kovan.shop.payment.infrastructure.MockPaymentGateway;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Pays orders the way a browser does: start, the simulated bank's page, the callback it posts. */
abstract class PaymentApiTest extends OrderingApiTest {

    static final String GOOD_CARD = "5528790000000008";
    static final String NO_FUNDS_CARD = "4111111111111129";
    static final String NO_3DS_CARD = "4131111111111117";
    static final String RIGHT_CODE = MockPaymentGateway.RIGHT_CODE;

    /** The page of a bank nobody has configured. */
    static final String BANK_ORIGIN = "https://acs.bank.example";

    static final String RESULT = "http://localhost:5173/odeme/sonuc";

    private static final Pattern INPUT =
            Pattern.compile("<input type=\"hidden\" name=\"([^\"]*)\" value=\"([^\"]*)\">");

    @Autowired
    ScriptedPaymentGateway gateway;

    /** Of the last {@link #order()}. */
    UUID variant;

    @BeforeEach
    void resetGateway() {
        gateway.reset();
    }

    // --- steps ---

    /** An unpaid order of the buyer: 2 pieces for 249.00 with shipping, 5 in stock before. */
    String order() {
        return order(buyer);
    }

    String order(Buyer who) {
        variant = variant("100.00", 5);
        inCart(who, variant, 2);
        return number(placed(checkout(who, UUID.randomUUID(), "249.00")));
    }

    MvcTestResult start(String number, String card) {
        return start(buyer, number, UUID.randomUUID().toString(), cardBody(card));
    }

    /**
     * @param who null for a guest
     * @param key null for none
     */
    MvcTestResult start(Buyer who, String number, String key, String body) {
        var request = mvc.post()
                .uri(ORDERS + "/" + number + "/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (who != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(who.id()));
        }
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return request.exchange();
    }

    static String cardBody(String number) {
        return cardBody("Ada Arı", number, "12", "2099", "123");
    }

    static String cardBody(String holder, String number, String month, String year, String cvc) {
        return "{\"cardHolderName\":\"%s\",\"cardNumber\":\"%s\",\"expireMonth\":\"%s\",\"expireYear\":\"%s\",\"cvc\":\"%s\"}"
                .formatted(holder, number, month, year, cvc);
    }

    /** Starts a payment that has to be accepted; returns the provider's number of it. */
    String started(String number, String card) {
        return providerPaymentId(start(number, card));
    }

    String providerPaymentId(MvcTestResult start) {
        assertThat(start).hasStatus(201);
        return inputs(json.readTree(start.getResponse().getContentAsByteArray())
                        .path("threeDsHtml")
                        .asString())
                .get("paymentId");
    }

    /** Enters a code at the bank; returns the fields its page posts back to the shop. */
    Map<String, String> bankAnswer(String providerPaymentId, String code) {
        MvcTestResult result = mvc.post()
                .uri(ThreeDsSimulator.PAGE_PATH)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("paymentId", providerPaymentId)
                .param("code", code)
                .exchange();
        assertThat(result).hasStatusOk();
        return inputs(text(result));
    }

    MvcTestResult callback(Map<String, String> fields) {
        var request = mvc.post()
                .uri(PaymentGateway.CALLBACK_PATH)
                .header(HttpHeaders.ORIGIN, BANK_ORIGIN)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED);
        for (Map.Entry<String, String> field : fields.entrySet()) {
            request = request.param(field.getKey(), field.getValue());
        }
        return request.exchange();
    }

    /** All steps of a payment, however it ends. */
    void pay(String number, String card, String code) {
        assertResultPage(callback(bankAnswer(started(number, card), code)), number);
    }

    /** A successful callback with the right signature. */
    static Map<String, String> signed(String conversationId, String providerPaymentId) {
        return MockPaymentGateway.signed(
                new ThreeDsCallback("success", providerPaymentId, "data", conversationId, "1", null));
    }

    static Map<String, String> inputs(String html) {
        Map<String, String> inputs = new LinkedHashMap<>();
        Matcher matcher = INPUT.matcher(html);
        while (matcher.find()) {
            inputs.put(matcher.group(1), matcher.group(2));
        }
        return inputs;
    }

    static String text(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    // --- state ---

    static void assertResultPage(MvcTestResult result, String number) {
        assertThat(result).hasStatus(303).hasHeader(HttpHeaders.LOCATION, RESULT + "?siparis=" + number);
    }

    /** "attempt status failure", oldest first; "-" for no failure. */
    List<String> attempts(String number) {
        return jdbc.sql("""
                        SELECT p.attempt_no || ' ' || p.status || ' ' || COALESCE(p.failure_code, '-')
                        FROM shop.payments p JOIN shop.orders o ON o.id = p.order_id
                        WHERE o.order_number = :number ORDER BY p.attempt_no
                        """).param("number", number).query(String.class).list();
    }

    /** "state lastFailure" as the customer sees it; "-" for no failure. */
    String payment(String number) {
        JsonNode payment = ok(getOrder(number)).path("payment");
        return payment.path("state").asString() + " "
                + payment.path("lastFailure").asString("-");
    }

    boolean capturing(String number) {
        return jdbc.sql("SELECT capture_started_at IS NOT NULL FROM shop.orders WHERE order_number = :number")
                .param("number", number)
                .query(Boolean.class)
                .single();
    }
}
