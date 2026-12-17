package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.application.ReservationExpiry;
import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.CaptureResult.Captured;
import com.kovan.shop.payment.application.PaymentGateway;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** The customer comes back from the bank (spec F4 §5.4, §5.5). */
class PaymentCallbackTest extends PaymentApiTest {

    @Autowired
    private ReservationExpiry expiry;

    /** Acceptance criterion 1. */
    @Test
    void aPaidOrder() {
        UUID honey = variant("100.00", 5);
        UUID pollen = variant("50.00", 9);
        inCart(buyer, honey, 2);
        inCart(buyer, pollen, 1);
        String number = number(placed(checkout("299.00")));

        pay(number, GOOD_CARD, RIGHT_CODE);

        JsonNode order = ok(getOrder(number));
        assertThat(order.path("status").asString()).isEqualTo("PAID");
        assertThat(order.path("paidAt").asString()).isNotEmpty();
        assertThat(order.path("payment").path("state").asString()).isEqualTo("PAID");
        assertThat(order.path("payment").path("cardLast4").asString()).isEqualTo("0008");
        assertThat(order.path("payment").path("cardAssociation").asString()).isEqualTo("MASTER_CARD");
        assertThat(history(number)).containsExactly("->PENDING_PAYMENT - customer", "PENDING_PAYMENT>PAID - -");
        assertThat(stock(honey)).isEqualTo(3);
        assertThat(stock(pollen)).isEqualTo(8);
        assertThat(cartQuantity(buyer, honey)).isZero();
        assertThat(cartQuantity(buyer, pollen)).isZero();
        assertThat(attempts(number)).containsExactly("1 SUCCEEDED -");
        assertThat(gateway.charges(number + "-1")).isEqualTo(1);
        // What refunds will need: one number for every line and one for shipping.
        assertThat(jdbc.sql("""
                        SELECT COALESCE(i.line_no::text, 'shipping') || ' ' || t.paid_price
                        FROM shop.payment_transactions t JOIN shop.payments p ON p.id = t.payment_id
                        LEFT JOIN shop.order_items i ON i.id = t.order_item_id
                        WHERE p.conversation_id = :id ORDER BY i.line_no NULLS LAST
                        """).param("id", number + "-1").query(String.class).list())
                .containsExactly("1 200.00", "2 50.00", "shipping 49.00");
    }

    /** Acceptance criterion 7, and spec §5.2: only what was ordered leaves the cart. */
    @Test
    void whatWasNotOrderedStaysInTheCart() {
        UUID soldOut = variant("100.00", 0);
        inCart(buyer, soldOut, 1);
        String number = order();
        UUID later = variant("10.00", 5);
        inCart(buyer, later, 1);
        jdbc.sql("UPDATE shop.cart_items SET quantity = 3 WHERE variant_id = :id")
                .param("id", variant)
                .update();

        pay(number, GOOD_CARD, RIGHT_CODE);

        assertThat(cartQuantity(buyer, soldOut)).isEqualTo(1);
        assertThat(cartQuantity(buyer, later)).isEqualTo(1);
        assertThat(cartQuantity(buyer, variant)).isEqualTo(1);
    }

    /** Acceptance criteria 2 and 16. */
    @Test
    void aDeclinedOrderCanBePaidWithAnotherCard() {
        String number = order();

        pay(number, NO_FUNDS_CARD, RIGHT_CODE);

        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(payment(number)).isEqualTo("AWAITING INSUFFICIENT_FUNDS");
        assertThat(capturing(number)).isFalse();
        assertThat(stock(variant)).isEqualTo(3);
        assertThat(cartQuantity(buyer, variant)).isEqualTo(2);

        pay(number, GOOD_CARD, RIGHT_CODE);

        assertThat(payment(number)).isEqualTo("PAID -");
        assertThat(attempts(number)).containsExactly("1 FAILED INSUFFICIENT_FUNDS", "2 SUCCEEDED -");
        assertThat(stock(variant)).isEqualTo(3);
        assertProblem(cancel(number), 409, "ORDER_INVALID_TRANSITION");
    }

    @ParameterizedTest
    @CsvSource({
        "4129111111111111, CARD_DECLINED, 10005",
        "4125111111111115, CARD_EXPIRED, 10054",
        "4124111111111116, CVC_INVALID, 10084",
        "4123111111111117, CARD_NOT_PERMITTED, 10057"
    })
    void theCustomerLearnsWhyTheBankRefused(String card, String failure, String providerCode) {
        String number = order();

        pay(number, card, RIGHT_CODE);

        assertThat(payment(number)).isEqualTo("AWAITING " + failure);
        assertThat(jdbc.sql("SELECT provider_error_code FROM shop.payments WHERE conversation_id = :id")
                        .param("id", number + "-1")
                        .query(String.class)
                        .single())
                .isEqualTo(providerCode);
    }

    @ParameterizedTest
    @CsvSource({GOOD_CARD + ", 000000", NO_3DS_CARD + ", " + RIGHT_CODE})
    void nothingIsChargedIfTheBankDoesNotRecogniseTheCustomer(String card, String code) {
        String number = order();

        pay(number, card, code);

        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(payment(number)).isEqualTo("AWAITING THREEDS_FAILED");
        assertThat(attempts(number)).containsExactly("1 FAILED THREEDS_FAILED");
        pay(number, GOOD_CARD, RIGHT_CODE);
        assertThat(status(number)).isEqualTo("PAID");
    }

    /** Acceptance criterion 11, whether the expiry job has come by or not. */
    @ParameterizedTest
    @CsvSource({"true, EXPIRED, 5", "false, PENDING_PAYMENT, 3"})
    void aLateCallbackChargesNothing(boolean jobHasRun, String status, int stock) {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);
        clock.advance(Duration.ofMinutes(16));
        if (jobHasRun) {
            expiry.run();
        }

        assertResultPage(callback(answer), number);

        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(status(number)).isEqualTo(status);
        assertThat(attempts(number)).containsExactly("1 FAILED ORDER_EXPIRED");
        assertThat(stock(variant)).isEqualTo(stock);
    }

    @Test
    void aCancelledOrderIsNotCharged() {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);
        assertThat(cancel(number)).hasStatusOk();

        assertResultPage(callback(answer), number);

        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(stock(variant)).isEqualTo(5);
    }

    /** Acceptance criterion 12 (at the same moment: PaymentConcurrencyTest). */
    @Test
    void aRepeatedCallbackChargesOnce() {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);

        assertResultPage(callback(answer), number);
        assertResultPage(callback(answer), number);

        assertThat(gateway.charges(number + "-1")).isEqualTo(1);
        assertThat(history(number)).hasSize(2);
        assertThat(stock(variant)).isEqualTo(3);
    }

    /** Acceptance criterion 15. */
    @Test
    void aReplacedAttemptIsNotCharged() {
        String number = order();
        Map<String, String> first = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);
        Map<String, String> second = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);

        assertResultPage(callback(first), number);
        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(attempts(number)).containsExactly("1 FAILED SUPERSEDED", "2 THREEDS_PENDING -");

        assertResultPage(callback(second), number);
        assertThat(status(number)).isEqualTo("PAID");
    }

    /** Acceptance criterion 13: every field the signature covers, and the signature itself. */
    @ParameterizedTest
    @CsvSource({
        "status, failure",
        "mdStatus, 0",
        "conversationData, other",
        "paymentId, 1",
        "signature, 0000",
        "signature, ''"
    })
    void aForgedCallbackChangesNothing(String field, String value) {
        String number = order();
        Map<String, String> answer = new HashMap<>(bankAnswer(started(number, GOOD_CARD), RIGHT_CODE));
        answer.put(field, value);

        assertResultPage(callback(answer), number);

        assertUntouched(number);
    }

    @Test
    void aMissingSignatureChangesNothing() {
        String number = order();
        Map<String, String> answer = new HashMap<>(bankAnswer(started(number, GOOD_CARD), RIGHT_CODE));
        answer.remove("signature");

        assertResultPage(callback(answer), number);

        assertUntouched(number);
    }

    /** Acceptance criterion 13: signed by the provider, but about another payment of it, or about none. */
    @Test
    void theProviderPaymentHasToBeTheOneThatWasStarted() {
        String number = order();
        started(number, GOOD_CARD);

        assertResultPage(callback(signed(number + "-1", "1")), number);
        assertResultPage(callback(signed(number + "-1", null)), number);

        assertUntouched(number);
    }

    private void assertUntouched(String number) {
        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(attempts(number)).containsExactly("1 THREEDS_PENDING -");
        assertThat(payment(number)).isEqualTo("AWAITING -");
    }

    /** Nothing of the request may end up in the address. */
    @Test
    void anUnknownPaymentLeadsToTheResultPageWithoutAnOrder() {
        for (Map<String, String> fields : List.of(
                Map.<String, String>of(),
                signed("KV-2026-000000-1", "1"),
                Map.of("conversationId", "https://evil.example"),
                Map.of("conversationId", "\0"))) {
            assertThat(callback(fields)).hasStatus(303).hasHeader(HttpHeaders.LOCATION, RESULT);
        }
    }

    /** Acceptance criterion 21, and spec §8.2: no token is needed, and a broken one does not matter. */
    @Test
    void anyBankMayPostTheCallbackButNotTheApi() {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);

        assertThat(mvc.post()
                        .uri(CHECKOUT)
                        .header(HttpHeaders.ORIGIN, BANK_ORIGIN)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(buyer.id()))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(buyer.addressId(), null, null, "249.00")))
                .hasStatus(403);

        var request = mvc.post()
                .uri(PaymentGateway.CALLBACK_PATH)
                .header(HttpHeaders.ORIGIN, "null")
                .header(HttpHeaders.AUTHORIZATION, "Bearer broken")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED);
        answer.forEach(request::param);
        MvcTestResult result = request.exchange();

        assertResultPage(result, number);
        assertThat(result).doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);
        assertThat(status(number)).isEqualTo("PAID");
    }

    /** Greedy refill gives one back every second, so more than 61 are sent. */
    @Test
    void callbacksAreLimitedPerAddress() {
        List<Integer> statuses = Stream.generate(() -> callback(Map.of()))
                .limit(80)
                .map(result -> result.getResponse().getStatus())
                .toList();

        assertThat(statuses.subList(0, 60)).containsOnly(303);
        assertThat(statuses).contains(429);
    }

    /** Behind a proxy everyone shares one address: forged posts must not keep a customer from paying. */
    @Test
    void aFloodOfForgedCallbacksDoesNotStopARealOne() {
        String number = order();
        Map<String, String> answer = bankAnswer(started(number, GOOD_CARD), RIGHT_CODE);
        for (int i = 0; i < 80; i++) {
            callback(Map.of());
        }

        assertResultPage(callback(answer), number);

        assertThat(status(number)).isEqualTo("PAID");
    }

    // --- answers that are not clear (spec §5.5) ---

    /** The provider says "charged", but about something else than what was asked for. */
    @ParameterizedTest
    @CsvSource({
        "price, 248.99, 249.00, TRY",
        "paidPrice, 249.00, 0.01, TRY",
        "currency, 249.00, 249.00, USD",
        "basketId, 249.00, 249.00, TRY",
        "paymentId, 249.00, 249.00, TRY",
        "conversationId, 249.00, 249.00, TRY"
    })
    void aChargeThatDoesNotMatchIsLeftOpen(String wrong, String price, String paidPrice, String currency) {
        String number = order();
        String paymentId = started(number, GOOD_CARD);
        gateway.onAuthorize(
                number + "-1",
                () -> new Captured(
                        wrong.equals("paymentId") ? "1" : paymentId,
                        wrong.equals("conversationId") ? "KV-2026-000000-1" : number + "-1",
                        wrong.equals("basketId") ? "KV-2026-000000" : number,
                        new BigDecimal(price),
                        new BigDecimal(paidPrice),
                        currency,
                        null,
                        null,
                        List.of()));

        assertResultPage(callback(bankAnswer(paymentId, RIGHT_CODE)), number);

        assertOpen(number);
    }

    static Stream<CaptureResult> unclearAnswers() {
        return Stream.of(new CaptureResult.Open("timeout"), new CaptureResult.Untrusted());
    }

    /** Acceptance criterion 14: neither expiry nor cancellation nor a new checkout touches the order. */
    @ParameterizedTest
    @MethodSource("unclearAnswers")
    void anUnclearAnswerIsLeftOpen(CaptureResult answer) {
        String number = order();
        gateway.onAuthorize(number + "-1", () -> answer);

        pay(number, GOOD_CARD, RIGHT_CODE);

        assertOpen(number);
        clock.advance(Duration.ofMinutes(16));
        expiry.run();
        assertProblem(cancel(number), 409, "PAYMENT_IN_PROGRESS");
        assertProblem(checkout("249.00"), 409, "PAYMENT_IN_PROGRESS");
        assertOpen(number);
    }

    @Test
    void anUnexpectedErrorWhileChargingIsLeftOpen() {
        String number = order();
        gateway.onAuthorize(number + "-1", () -> {
            throw new IllegalStateException("bug");
        });

        pay(number, GOOD_CARD, RIGHT_CODE);

        assertOpen(number);
    }

    private void assertOpen(String number) {
        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");
        assertThat(payment(number)).isEqualTo("PROCESSING -");
        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(3);
    }

    /** The money is taken: what is wrong with the details is for later. */
    @Test
    void aPaymentIsRecordedWhateverItsDetails() {
        String number = order();
        String paymentId = started(number, GOOD_CARD);
        gateway.onAuthorize(
                number + "-1",
                () -> new Captured(
                        paymentId,
                        number + "-1",
                        number,
                        new BigDecimal("249"),
                        new BigDecimal("249.0"),
                        "TRY",
                        "X".repeat(60),
                        "Y".repeat(60),
                        List.of(new Captured.Item("no-uuid", "77", new BigDecimal("249.00")))));

        assertResultPage(callback(bankAnswer(paymentId, RIGHT_CODE)), number);

        assertThat(status(number)).isEqualTo("PAID");
        assertThat(attempts(number)).containsExactly("1 SUCCEEDED -");
    }
}
