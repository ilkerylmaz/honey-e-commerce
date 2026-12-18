package com.kovan.shop.payment.infrastructure;

import static com.kovan.shop.payment.infrastructure.IyzicoPaymentGateway.AUTHORIZE_PATH;
import static com.kovan.shop.payment.infrastructure.IyzicoPaymentGateway.CANCEL_PATH;
import static com.kovan.shop.payment.infrastructure.IyzicoPaymentGateway.INITIALIZE_PATH;
import static com.kovan.shop.payment.infrastructure.IyzicoPaymentGateway.REFUND_PATH;
import static com.kovan.shop.payment.infrastructure.IyzicoPaymentGateway.RETRIEVE_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.CaptureResult.Captured;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.RefundResult;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.domain.CardDetails;
import com.kovan.shop.payment.domain.RefundFailure;
import com.kovan.shop.payment.domain.SensitiveText;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The requests to iyzico and what its answers mean (spec F4 §5.5, §8.1), against a mock server. */
class IyzicoPaymentGatewayTest {

    private static final String URL = "https://iyzico.example";

    /** Key and signature of the example in iyzico's documentation ("Response Signature Validation"). */
    private static final String SECRET_KEY = "sandbox-qaIiLIxhjMgx3LSKIVvp6j17NunHOFtD";

    private static final String DOCUMENTED_SIGNATURE =
            "836c3a6c8db86c81043f2ca74edb13518b54a813f454f8dd762f0dd658610173";

    private static final String CONVERSATION = "KV-2026-000001-1";
    private static final UUID ITEM = UUID.fromString("0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10");
    private static final UUID BUYER = UUID.fromString("5d3f2c1b-1111-4222-8333-944455556666");

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final IyzicoPaymentGateway gateway = new IyzicoPaymentGateway(
            new IyzicoClient(URL, "api-key", SECRET_KEY, builder),
            SECRET_KEY,
            "74300864791",
            "https://api.shop.example");

    private static PaymentGateway.InitializeCommand initializeCommand(String shippingFee, String firstName) {
        PayableOrder.Address shipping =
                new PayableOrder.Address("Ada Arı", "+905551112233", "İstanbul", "Kadıköy", "Çiçek Sokak 1", null);
        PayableOrder.Address billing =
                new PayableOrder.Address("Ege Arı", "+905551112244", "İzmir", "Konak", "Petek Sokak 2", "35250");
        BigDecimal fee = new BigDecimal(shippingFee);
        PayableOrder order = new PayableOrder(
                UUID.randomUUID(),
                "KV-2026-000001",
                new BigDecimal("379.80").add(fee),
                "TRY",
                fee,
                List.of(new PayableOrder.Item(ITEM, "Çiçek Balı", new BigDecimal("379.80"))),
                new PayableOrder.Buyer(BUYER, firstName, firstName == null ? null : "Arı", "ada@example.com"),
                shipping,
                billing);
        CardDetails card = new CardDetails(
                "Ada Arı",
                SensitiveText.of("5528790000000008"),
                SensitiveText.of("12"),
                SensitiveText.of("2030"),
                SensitiveText.of("123"));
        return new PaymentGateway.InitializeCommand(CONVERSATION, order, card, "203.0.113.7");
    }

    private static PaymentGateway.AuthorizeCommand authorizeCommand(String conversationData) {
        return new PaymentGateway.AuthorizeCommand(
                "conversationId", "22416032", conversationData, "basketId", new BigDecimal("10.50"), "TRY");
    }

    private void answer(String path, String body) {
        server.expect(requestTo(URL + path)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private InitializeResult initialize() {
        return gateway.initialize(initializeCommand("49.00", "Ada"));
    }

    private CaptureResult authorize() {
        return gateway.authorize(authorizeCommand(null));
    }

    private CaptureResult retrieve() {
        return gateway.retrieve("conversationId", "22416032");
    }

    // --- requests ---

    @Test
    void initializeSendsTheWholeOrder() {
        server.expect(requestTo(URL + INITIALIZE_PATH))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"locale": "tr", "conversationId": "KV-2026-000001-1", "price": "428.80", "paidPrice": "428.80",
                         "currency": "TRY", "installment": 1, "paymentChannel": "WEB", "basketId": "KV-2026-000001",
                         "paymentGroup": "PRODUCT",
                         "callbackUrl": "https://api.shop.example/api/v1/payments/iyzico/callback",
                         "paymentCard": {"cardHolderName": "Ada Arı", "cardNumber": "5528790000000008",
                           "expireMonth": "12", "expireYear": "2030", "cvc": "123", "registerCard": 0},
                         "buyer": {"id": "5d3f2c1b-1111-4222-8333-944455556666", "name": "Ada", "surname": "Arı",
                           "identityNumber": "74300864791", "email": "ada@example.com", "gsmNumber": "+905551112233",
                           "registrationAddress": "Çiçek Sokak 1 Kadıköy", "city": "İstanbul", "country": "Turkey",
                           "ip": "203.0.113.7"},
                         "shippingAddress": {"contactName": "Ada Arı", "address": "Çiçek Sokak 1 Kadıköy",
                           "city": "İstanbul", "country": "Turkey"},
                         "billingAddress": {"contactName": "Ege Arı", "address": "Petek Sokak 2 Konak",
                           "zipCode": "35250", "city": "İzmir", "country": "Turkey"},
                         "basketItems": [
                           {"id": "0b6c1c1e-9d43-4b55-9a51-0f4d1c2b7a10", "price": "379.80", "name": "Çiçek Balı",
                            "category1": "Arı ürünleri", "itemType": "PHYSICAL"},
                           {"id": "SHIPPING", "price": "49.00", "name": "Kargo", "category1": "Kargo",
                            "itemType": "VIRTUAL"}]}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        initialize();

        server.verify();
    }

    @Test
    void freeShippingIsNoBasketItemAndAMissingNameComesFromTheAddress() {
        server.expect(requestTo(URL + INITIALIZE_PATH))
                .andExpect(content().json("""
                        {"price": "379.80", "buyer": {"name": "Ada Arı", "surname": "Ada Arı"},
                         "basketItems": [{"price": "379.80"}]}
                        """))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        gateway.initialize(initializeCommand("0.00", null));

        server.verify();
    }

    /** iyzico checks the signature over exactly the bytes it gets. */
    @Test
    void everyRequestIsSigned() {
        server.expect(requestTo(URL + INITIALIZE_PATH))
                .andExpect(request -> {
                    String[] header = request.getHeaders()
                            .getFirst(HttpHeaders.AUTHORIZATION)
                            .split(" ");
                    String random = request.getHeaders().getFirst("x-iyzi-rnd");
                    String body = ((MockClientHttpRequest) request).getBodyAsString(StandardCharsets.UTF_8);
                    assertThat(random).hasSize(32);
                    assertThat(header[0]).isEqualTo("IYZWSv2");
                    assertThat(new String(Base64.getDecoder().decode(header[1]), StandardCharsets.UTF_8))
                            .isEqualTo("apiKey:api-key&randomKey:" + random + "&signature:"
                                    + HmacSha256.hex(SECRET_KEY, random + INITIALIZE_PATH + body));
                })
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        initialize();

        server.verify();
    }

    @Test
    void authorizeSendsWhatToCharge() {
        server.expect(requestTo(URL + AUTHORIZE_PATH))
                .andExpect(content().json("""
                        {"locale": "tr", "conversationId": "conversationId", "paymentId": "22416032",
                         "conversationData": "data", "paidPrice": "10.50", "basketId": "basketId", "currency": "TRY"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL + AUTHORIZE_PATH))
                .andExpect(content().string(not(containsString("conversationData"))))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        gateway.authorize(authorizeCommand("data"));
        gateway.authorize(authorizeCommand(""));

        server.verify();
    }

    // --- initialize ---

    private static String prepared(String signature, String html) {
        return """
                {"status": "success", "conversationId": "%s", "paymentId": "77", "signature": "%s",
                 "threeDSHtmlContent": "%s", "systemTime": 1685539494559}
                """.formatted(CONVERSATION, signature, html);
    }

    private static String base64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theBanksPageIsDecoded() {
        answer(
                INITIALIZE_PATH,
                prepared(HmacSha256.ofFields(SECRET_KEY, "77", CONVERSATION), base64("<html>Doğrula</html>")));

        assertThat(initialize()).isEqualTo(new InitializeResult.Prepared("77", "<html>Doğrula</html>"));
    }

    @Test
    void anUnusableAnswerToInitializeIsNoPage() {
        String signature = HmacSha256.ofFields(SECRET_KEY, "77", CONVERSATION);
        answer(INITIALIZE_PATH, prepared("00", base64("<html>")));
        answer(INITIALIZE_PATH, prepared(signature, base64("<html>")).replace(CONVERSATION, "KV-2026-000002-1"));
        answer(INITIALIZE_PATH, prepared(signature, ""));
        answer(INITIALIZE_PATH, prepared(signature, "A"));

        assertThat(initialize()).isEqualTo(new InitializeResult.Unavailable("answer with a wrong signature"));
        assertThat(initialize()).isEqualTo(new InitializeResult.Unavailable("answer with a wrong signature"));
        assertThat(initialize()).isEqualTo(new InitializeResult.Unavailable("answer without a 3D Secure page"));
        assertThat(initialize()).isEqualTo(new InitializeResult.Unavailable("answer without a 3D Secure page"));
    }

    private static String failure(String code) {
        return """
                {"status": "failure", "errorCode": "%s", "errorMessage": "Kart 5528790000000008", "errorGroup": "X"}
                """.formatted(code);
    }

    @Test
    void aRefusedCardIsNotAnOutage() {
        answer(INITIALIZE_PATH, failure("10051"));
        answer(INITIALIZE_PATH, failure("12"));
        answer(INITIALIZE_PATH, failure("11"));

        assertThat(initialize()).isEqualTo(new InitializeResult.Rejected(PaymentFailure.INSUFFICIENT_FUNDS, "10051"));
        assertThat(initialize()).isEqualTo(new InitializeResult.Rejected(PaymentFailure.CARD_DECLINED, "12"));
        assertThat(initialize()).isEqualTo(new InitializeResult.Unavailable("error code 11"));
    }

    // --- authorize and retrieve ---

    /** The answer in iyzico's documentation, with an amount that has trailing zeros. */
    private static String charged(String extra) {
        return """
                {"status": "success", "locale": "tr", "conversationId": "conversationId", "price": 10.50000000,
                 "paidPrice": 10.5, "paymentId": "22416032", "currency": "TRY", "basketId": "basketId",
                 "cardAssociation": "MASTER_CARD", "cardFamily": "Paraf", "binNumber": "55287900",
                 "itemTransactions": [
                   {"itemId": "a", "paymentTransactionId": "24", "price": 10.5, "paidPrice": 10.5, "unknown": 1}],
                 "signature": "%s"%s}
                """.formatted(DOCUMENTED_SIGNATURE, extra);
    }

    @Test
    void aSignedSuccessIsCharged() {
        answer(AUTHORIZE_PATH, charged(", \"fraudStatus\": 1"));
        answer(RETRIEVE_PATH, charged(", \"fraudStatus\": 1, \"paymentStatus\": \"SUCCESS\""));

        for (CaptureResult result : List.of(authorize(), retrieve())) {
            assertThat(result).isInstanceOfSatisfying(Captured.class, captured -> {
                assertThat(captured.providerPaymentId()).isEqualTo("22416032");
                assertThat(captured.conversationId()).isEqualTo("conversationId");
                assertThat(captured.basketId()).isEqualTo("basketId");
                assertThat(captured.price()).isEqualByComparingTo("10.50");
                assertThat(captured.paidPrice()).isEqualByComparingTo("10.50");
                assertThat(captured.currency()).isEqualTo("TRY");
                assertThat(captured.association()).isEqualTo("MASTER_CARD");
                assertThat(captured.family()).isEqualTo("Paraf");
                assertThat(captured.items()).containsExactly(new Captured.Item("a", "24", new BigDecimal("10.5")));
            });
        }
    }

    /** A changed amount, order, payment or currency no longer fits the signature. */
    @ParameterizedTest
    @CsvSource({
        "'\"paidPrice\": 10.5, \"paymentId\"', '\"paidPrice\": 10.4, \"paymentId\"'",
        "'\"basketId\": \"basketId\"', '\"basketId\": \"other\"'",
        "22416032, 22416033",
        "TRY, USD",
        "836c, 936c"
    })
    void aWrongSignatureSaysNothing(String signed, String changed) {
        String answer = charged(", \"fraudStatus\": 1");
        assertThat(answer).contains(signed);
        answer(AUTHORIZE_PATH, answer.replace(signed, changed));

        assertThat(authorize()).isEqualTo(new CaptureResult.Untrusted());
    }

    @Test
    void theFraudCheckDecides() {
        answer(AUTHORIZE_PATH, charged(", \"fraudStatus\": 0"));
        answer(AUTHORIZE_PATH, charged(""));
        answer(AUTHORIZE_PATH, charged(", \"fraudStatus\": -1"));

        assertThat(authorize()).isInstanceOf(CaptureResult.Open.class);
        assertThat(authorize()).isInstanceOf(CaptureResult.Open.class);
        assertThat(authorize()).isEqualTo(new CaptureResult.Declined(PaymentFailure.CARD_DECLINED, null));
    }

    @Test
    void onlyAClearRefusalIsADecline() {
        answer(AUTHORIZE_PATH, failure("10051"));
        answer(AUTHORIZE_PATH, failure("10219"));
        answer(AUTHORIZE_PATH, failure("1"));
        server.expect(requestTo(URL + AUTHORIZE_PATH))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(failure("10057")));

        assertThat(authorize()).isEqualTo(new CaptureResult.Declined(PaymentFailure.INSUFFICIENT_FUNDS, "10051"));
        assertThat(authorize()).isEqualTo(new CaptureResult.Open("error code 10219"));
        assertThat(authorize()).isEqualTo(new CaptureResult.Open("error code 1"));
        assertThat(authorize()).isEqualTo(new CaptureResult.Declined(PaymentFailure.CARD_NOT_PERMITTED, "10057"));
    }

    /** A refusal in a server error or in something unreadable is none. */
    @Test
    void noUsableAnswerLeavesThePaymentOpen() {
        server.expect(requestTo(URL + AUTHORIZE_PATH))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body(failure("10051")));
        answer(AUTHORIZE_PATH, "<html>Bakım</html>");
        answer(AUTHORIZE_PATH, "");
        answer(AUTHORIZE_PATH, "null");
        answer(AUTHORIZE_PATH, "{\"errorCode\": \"10051\"}");
        server.expect(requestTo(URL + AUTHORIZE_PATH)).andRespond(withException(new SocketTimeoutException("x")));
        server.expect(requestTo(URL + AUTHORIZE_PATH)).andRespond(withException(new IOException("5528790000000008")));

        assertThat(authorize()).isEqualTo(new CaptureResult.Open("HTTP 502"));
        for (int i = 0; i < 4; i++) {
            assertThat(authorize()).isEqualTo(new CaptureResult.Open("unreadable answer, HTTP 200"));
        }
        assertThat(authorize()).isEqualTo(new CaptureResult.Open("no answer (SocketTimeoutException)"));
        assertThat(authorize()).isEqualTo(new CaptureResult.Open("no answer (IOException)"));
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"INIT_THREEDS", "CALLBACK_THREEDS"})
    void aPaymentStillAtTheBankWasNotRequested(String status) {
        answer(RETRIEVE_PATH, "{\"status\": \"success\", \"paymentStatus\": \"" + status + "\"}");

        assertThat(retrieve()).isEqualTo(new CaptureResult.NotRequested());
    }

    @Test
    void whatRetrieveSaysAboutFailures() {
        answer(RETRIEVE_PATH, "{\"status\": \"failure\", \"errorCode\": \"10084\", \"paymentStatus\": \"FAILURE\"}");
        answer(RETRIEVE_PATH, "{\"status\": \"success\", \"paymentStatus\": \"FAILURE\"}");
        // The question failed, not the payment.
        answer(RETRIEVE_PATH, failure("5087"));
        answer(RETRIEVE_PATH, "{\"status\": \"success\", \"paymentStatus\": \"PENDING\"}");

        assertThat(retrieve()).isEqualTo(new CaptureResult.Declined(PaymentFailure.CVC_INVALID, "10084"));
        assertThat(retrieve()).isEqualTo(new CaptureResult.Declined(PaymentFailure.CARD_DECLINED, null));
        assertThat(retrieve()).isEqualTo(new CaptureResult.Open("error code 5087"));
        assertThat(retrieve()).isEqualTo(new CaptureResult.Open("unknown payment status"));
    }

    /** payments.provider_error_code has 20 characters, and the code is logged. */
    @Test
    void aStrangeErrorCodeIsDropped() {
        answer(AUTHORIZE_PATH, failure("Kart 5528790000000008"));

        assertThat(authorize()).isEqualTo(new CaptureResult.Open("error code null"));
    }

    @Test
    void callbacksAreCheckedWithTheSecretKey() {
        ThreeDsCallback unsigned = new ThreeDsCallback("success", "77", null, CONVERSATION, "1", null);
        ThreeDsCallback signed = new ThreeDsCallback(
                "success", "77", null, CONVERSATION, "1", CallbackSignature.of(unsigned, SECRET_KEY));

        assertThat(gateway.verifyCallback(signed)).isTrue();
        assertThat(gateway.verifyCallback(unsigned)).isFalse();
    }

    // --- giving money back ---

    private RefundResult cancel() {
        return gateway.cancel(
                new PaymentGateway.CancelCommand("KV-2026-000001-R1", "22416032", new BigDecimal("428.80"), "TRY"));
    }

    private RefundResult refund() {
        return gateway.refund(new PaymentGateway.RefundCommand(
                "KV-2026-000001-R1", "22416032", "24", new BigDecimal("379.80"), "TRY"));
    }

    private static String cancelled() {
        return """
                {"status": "success", "locale": "tr", "systemTime": 1685539494559, "paymentId": "22416032",
                 "conversationId": "KV-2026-000001-R1", "price": 428.8, "currency": "TRY", "authCode": "1",
                 "hostReference": "h", "cancelHostReference": "c-1"}
                """;
    }

    private static String refunded() {
        return """
                {"status": "success", "locale": "tr", "systemTime": 1685539494559, "paymentId": "22416032",
                 "paymentTransactionId": "24", "conversationId": "KV-2026-000001-R1", "price": 379.80,
                 "currency": "TRY", "hostReference": "h", "refundHostReference": "r-1", "retryable": false,
                 "signature": "%s"}
                """.formatted(HmacSha256.hex(SECRET_KEY, "22416032:379.8:TRY:KV-2026-000001-R1"));
    }

    @Test
    void whatIsSentToGiveMoneyBack() {
        server.expect(requestTo(URL + CANCEL_PATH))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"locale": "tr", "conversationId": "KV-2026-000001-R1", "paymentId": "22416032"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL + REFUND_PATH))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"locale": "tr", "conversationId": "KV-2026-000001-R1", "paymentTransactionId": "24",
                         "price": "379.80", "currency": "TRY"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cancel();
        refund();

        server.verify();
    }

    @Test
    void moneyThatWentBack() {
        answer(CANCEL_PATH, cancelled());
        answer(REFUND_PATH, refunded());

        assertThat(cancel()).isEqualTo(new RefundResult.Refunded("c-1"));
        assertThat(refund()).isEqualTo(new RefundResult.Refunded("r-1"));
    }

    /** iyzico does not sign it, so every part has to be what was asked for. Acceptance criterion 18 (spec F5). */
    @ParameterizedTest
    @CsvSource({
        "'\"price\": 428.8', '\"price\": 428.7'",
        "'\"price\": 428.8,', ''",
        "22416032, 22416033",
        "TRY, USD",
        "000001-R1, 000002-R1"
    })
    void aCancellationOfSomethingElseIsNotTrusted(String right, String wrong) {
        assertThat(cancelled()).contains(right);
        answer(CANCEL_PATH, cancelled().replace(right, wrong));

        assertThat(cancel()).isEqualTo(new RefundResult.Untrusted());
    }

    /** Acceptance criterion 18 (spec F5). The signature does not cover the item. */
    @ParameterizedTest
    @CsvSource({
        "'\"price\": 379.80', '\"price\": 379.70'",
        "22416032, 22416033",
        "'\"24\"', '\"25\"'",
        "TRY, USD",
        "000001-R1, 000002-R1",
        "'\"signature\"', '\"unsigned\"'"
    })
    void aRefundThatDoesNotFitIsNotTrusted(String right, String wrong) {
        assertThat(refunded()).contains(right);
        answer(REFUND_PATH, refunded().replace(right, wrong));

        assertThat(refund()).isEqualTo(new RefundResult.Untrusted());
    }

    /** Rightly signed, but about less money than was asked for. */
    @Test
    void aSignedRefundOfAnotherAmountIsNotTrusted() {
        answer(REFUND_PATH, """
                {"status": "success", "paymentId": "22416032", "paymentTransactionId": "24", "price": 1.0,
                 "conversationId": "KV-2026-000001-R1", "currency": "TRY", "signature": "%s"}
                """.formatted(HmacSha256.hex(SECRET_KEY, "22416032:1:TRY:KV-2026-000001-R1")));

        assertThat(refund()).isEqualTo(new RefundResult.Untrusted());
    }

    @Test
    void refusedRefunds() {
        answer(CANCEL_PATH, failure("10220"));
        answer(REFUND_PATH, failure("10223"));
        answer(REFUND_PATH, failure("10245"));

        assertThat(cancel()).isEqualTo(new RefundResult.Refused(RefundFailure.REFUSED, "10220"));
        assertThat(refund()).isEqualTo(new RefundResult.Refused(RefundFailure.TRY_TOMORROW, "10223"));
        assertThat(refund()).isEqualTo(new RefundResult.Unclear("error code 10245", "10245"));
    }

    /** The sandbox's answers, 2026-12-18. The order must not go on as if it were paid. */
    @Test
    void moneyThatWentBackBeforeIsNoRefusal() {
        answer(CANCEL_PATH, failure("8514"));
        answer(CANCEL_PATH, failure("5088"));
        answer(REFUND_PATH, failure("5093"));

        assertThat(cancel()).isEqualTo(new RefundResult.Unclear("error code 8514", "8514"));
        assertThat(cancel()).isEqualTo(new RefundResult.Unclear("error code 5088", "5088"));
        assertThat(refund()).isEqualTo(new RefundResult.Unclear("error code 5093", "5093"));
    }

    @Test
    void noUsableAnswerToARefundIsUnclear() {
        server.expect(requestTo(URL + CANCEL_PATH))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body(failure("10220")));
        answer(CANCEL_PATH, "");
        answer(CANCEL_PATH, "{\"status\": \"failure\"}");
        server.expect(requestTo(URL + REFUND_PATH)).andRespond(withException(new SocketTimeoutException("x")));

        assertThat(cancel()).isEqualTo(new RefundResult.Unclear("HTTP 502", null));
        assertThat(cancel()).isEqualTo(new RefundResult.Unclear("unreadable answer, HTTP 200", null));
        assertThat(cancel()).isEqualTo(new RefundResult.Unclear("error code null", null));
        assertThat(refund()).isEqualTo(new RefundResult.Unclear("no answer (SocketTimeoutException)", null));
        server.verify();
    }
}
