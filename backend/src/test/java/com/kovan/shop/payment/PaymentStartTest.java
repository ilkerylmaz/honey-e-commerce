package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.kovan.shop.payment.application.InitializeResult;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** POST /orders/{number}/payments (spec F4 §5.4, §5.8). */
class PaymentStartTest extends PaymentApiTest {

    @Test
    void answersWithTheWayToTheBankAndChargesNothing() {
        String number = order();

        MvcTestResult result = start(number, GOOD_CARD);

        assertThat(result).hasStatus(201);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.threeDsHtml")
                .asString()
                .contains("action=\"http://localhost:8080/api/v1/payments/mock/3ds\"");
        assertThat(attempts(number)).containsExactly("1 THREEDS_PENDING -");
        assertThat(payment(number)).isEqualTo("AWAITING -");
        assertThat(capturing(number)).isFalse();
        assertThat(gateway.charges(number + "-1")).isZero();
        assertThat(jdbc.sql("""
                        SELECT provider || ' ' || amount || ' ' || currency || ' ' || card_last4 FROM shop.payments
                        WHERE conversation_id = :id
                        """).param("id", number + "-1").query(String.class).single())
                .isEqualTo("MOCK 249.00 TRY 0008");
    }

    /** Acceptance criterion 17. */
    @Test
    void onlyTheCustomerCanPay() {
        String number = order();
        String key = UUID.randomUUID().toString();

        assertProblem(start(null, number, key, cardBody(GOOD_CARD)), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(start(buyer(), number, key, cardBody(GOOD_CARD)), 404, "RESOURCE_NOT_FOUND");
        assertProblem(start(buyer, "KV-2026-999999", key, cardBody(GOOD_CARD)), 404, "RESOURCE_NOT_FOUND");
        assertThat(attempts(number)).isEmpty();
    }

    @Test
    void aBannedCustomerCannotPay() {
        String number = order();
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", buyer.id())
                .update();

        assertProblem(start(number, GOOD_CARD), 403, "AUTH_ACCOUNT_DISABLED");
    }

    @Test
    void theKeyIsRequired() {
        String number = order();

        assertProblem(start(buyer, number, null, cardBody(GOOD_CARD)), 400, "VALIDATION_FAILED");
        assertProblem(start(buyer, number, "x", cardBody(GOOD_CARD)), 400, "VALIDATION_FAILED");
    }

    @Test
    void theSameKeyStartsNoSecondAttempt() {
        String number = order();
        String key = UUID.randomUUID().toString();
        assertThat(start(buyer, number, key, cardBody(GOOD_CARD))).hasStatus(201);

        assertProblem(start(buyer, number, key, cardBody(GOOD_CARD)), 409, "PAYMENT_ALREADY_STARTED");

        assertThat(attempts(number)).containsExactly("1 THREEDS_PENDING -");
    }

    /** Also before the expiry job has come by (spec §5.6). */
    @Test
    void onlyAnOrderThatWaitsForAPaymentCanBePaid() {
        String overdue = order();
        clock.advance(Duration.ofMinutes(16));
        assertProblem(start(overdue, GOOD_CARD), 409, "ORDER_NOT_PAYABLE");
        clock.reset();

        assertThat(cancel(overdue)).hasStatusOk();
        assertProblem(start(overdue, GOOD_CARD), 409, "ORDER_NOT_PAYABLE");
        assertThat(attempts(overdue)).isEmpty();

        String paid = order(buyer = buyer());
        pay(paid, GOOD_CARD, RIGHT_CODE);
        assertProblem(start(paid, GOOD_CARD), 409, "ORDER_NOT_PAYABLE");
    }

    @Test
    void noSecondPaymentWhileTheResultOfOneIsOpen() {
        String number = order();
        startCapture(number);

        assertProblem(start(number, GOOD_CARD), 409, "PAYMENT_IN_PROGRESS");
        // The open result counts for longer than the time to pay.
        clock.advance(Duration.ofMinutes(16));
        assertProblem(start(number, GOOD_CARD), 409, "PAYMENT_IN_PROGRESS");
    }

    @Test
    void aNewAttemptReplacesTheUnfinishedOne() {
        String number = order();
        started(number, GOOD_CARD);

        started(number, GOOD_CARD);

        assertThat(attempts(number)).containsExactly("1 FAILED SUPERSEDED", "2 THREEDS_PENDING -");
        assertThat(payment(number)).isEqualTo("AWAITING -");
    }

    @Test
    void aRefusedCardFailsTheAttemptAndTheNextOneForgetsWhy() {
        String number = order();

        // A valid number, but none the simulation knows.
        assertProblem(start(number, "4242424242424242"), 422, "PAYMENT_CARD_REJECTED");

        assertThat(attempts(number)).containsExactly("1 FAILED CARD_DECLINED");
        assertThat(payment(number)).isEqualTo("AWAITING CARD_DECLINED");

        started(number, GOOD_CARD);
        assertThat(payment(number)).isEqualTo("AWAITING -");
    }

    @Test
    void anUnreachableProviderFailsTheAttempt() {
        String number = order();
        gateway.onInitialize(number + "-1", () -> new InitializeResult.Unavailable("timeout"));
        gateway.onInitialize(number + "-2", () -> {
            throw new IllegalStateException("bug");
        });

        assertProblem(start(number, GOOD_CARD), 502, "PAYMENT_PROVIDER_UNAVAILABLE");
        assertProblem(start(number, GOOD_CARD), 502, "PAYMENT_PROVIDER_UNAVAILABLE");

        assertThat(attempts(number)).containsExactly("1 FAILED PROVIDER_UNAVAILABLE", "2 FAILED PROVIDER_UNAVAILABLE");
        assertThat(payment(number)).isEqualTo("AWAITING -");
        assertThat(start(number, GOOD_CARD)).hasStatus(201);
    }

    /** The second tab is faster than the provider's answer to the first one, good or bad. */
    @Test
    void anAttemptReplacedWhileTheProviderAnswersChangesNothing() {
        String number = order();
        gateway.onInitialize(number + "-1", () -> {
            started(number, GOOD_CARD);
            return new InitializeResult.Prepared("1", "<html></html>");
        });
        assertProblem(start(number, GOOD_CARD), 409, "PAYMENT_ALREADY_STARTED");

        gateway.onInitialize(number + "-3", () -> {
            started(number, GOOD_CARD);
            return new InitializeResult.Unavailable("timeout");
        });
        assertProblem(start(number, GOOD_CARD), 502, "PAYMENT_PROVIDER_UNAVAILABLE");

        assertThat(attempts(number))
                .containsExactly(
                        "1 FAILED SUPERSEDED", "2 FAILED SUPERSEDED", "3 FAILED SUPERSEDED", "4 THREEDS_PENDING -");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Ada Arı   | 5528790000000009    | 12 | 2099 | 123  | cardNumber     | CARD_NUMBER_INVALID
            Ada Arı   | 552879000000        | 12 | 2099 | 123  | cardNumber     | CARD_NUMBER_INVALID
            Ada Arı   | 5528-7900-0000-0008 | 12 | 2099 | 123  | cardNumber     | CARD_NUMBER_INVALID
            Ada Arı   | 5528790000000008    | 13 | 2099 | 123  | expireMonth    | CARD_EXPIRED
            Ada Arı   | 5528790000000008    | 0  | 2099 | 123  | expireMonth    | CARD_EXPIRED
            Ada Arı   | 5528790000000008    | 12 | 99   | 123  | expireYear     | CARD_EXPIRED
            Ada Arı   | 5528790000000008    | 12 | 2020 | 123  | expireMonth    | CARD_EXPIRED
            Ada Arı   | 5528790000000008    | 12 | 2099 | 12   | cvc            | CARD_CVC_INVALID
            Ada Arı   | 5528790000000008    | 12 | 2099 | 1234 | cvc            | CARD_CVC_INVALID
            Ada Arı   | 374427000000003     | 12 | 2099 | 123  | cvc            | CARD_CVC_INVALID
            A         | 5528790000000008    | 12 | 2099 | 123  | cardHolderName | Size
            Ada\\tArı | 5528790000000008    | 12 | 2099 | 123  | cardHolderName | CARD_HOLDER_INVALID
            """)
    void impossibleCardsAreRefused(
            String holder, String card, String month, String year, String cvc, String field, String code) {
        String number = order();

        MvcTestResult result =
                start(buyer, number, UUID.randomUUID().toString(), cardBody(holder, card, month, year, cvc));

        assertFieldErrors(result, tuple(field, code));
        assertThat(text(result)).doesNotContain(card);
        assertThat(attempts(number)).isEmpty();
    }

    /** A JSON number would lose the zero a CVC may start with. */
    @Test
    void theDigitsAreText() {
        assertProblem(
                start(
                        buyer,
                        order(),
                        UUID.randomUUID().toString(),
                        cardBody(GOOD_CARD).replace("\"123\"", "123")),
                400,
                "VALIDATION_FAILED");
    }

    @Test
    void everyFieldIsRequired() {
        assertFieldErrors(
                start(buyer, order(), UUID.randomUUID().toString(), "{}"),
                tuple("cardHolderName", "NotBlank"),
                tuple("cardNumber", "NotNull"),
                tuple("expireMonth", "NotNull"),
                tuple("expireYear", "NotNull"),
                tuple("cvc", "NotNull"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"5528 7900 0000 0008", " 5528790000000008 "})
    void spacesInTheNumberDoNotMatter(String card) {
        assertThat(start(buyer, order(), UUID.randomUUID().toString(), cardBody("Ada", card, "1", "2099", "123")))
                .hasStatus(201);
    }

    @Test
    void anAmericanExpressCardHasFourDigits() {
        String number = order();

        assertThat(start(
                        buyer,
                        number,
                        UUID.randomUUID().toString(),
                        cardBody("Ada", "374427000000003", "12", "2099", "1234")))
                .hasStatus(201);
    }

    /** Acceptance criterion 25. The bucket gives one attempt back every 90 seconds. */
    @Test
    void attemptsAreLimitedPerCustomer() {
        String number = order();
        for (int attempt = 1; attempt <= 10; attempt++) {
            assertThat(start(number, GOOD_CARD)).hasStatus(201);
        }

        assertProblem(start(number, GOOD_CARD), 429, "RATE_LIMITED");

        Buyer other = buyer();
        assertThat(start(other, order(other), UUID.randomUUID().toString(), cardBody(GOOD_CARD)))
                .hasStatus(201);
    }
}
