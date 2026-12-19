package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.AsyncTasks;
import com.kovan.shop.RecordingMailSender;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.common.infrastructure.events.EventPublicationMaintenance;
import com.kovan.shop.ordering.application.ReservationExpiry;
import com.kovan.shop.payment.application.PaymentReconciliation;
import com.kovan.shop.payment.application.RefundResult;
import com.kovan.shop.payment.domain.RefundFailure;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Acceptance criteria 6 to 13, 16 to 18, 22, 26 and 28 of spec F5, as far as they are about refunds. */
class RefundFlowTest extends RefundApiTest {

    @Autowired
    private RecordingMailSender mails;

    @Autowired
    private AsyncTasks tasks;

    @Autowired
    private PaymentReconciliation reconciliation;

    @Autowired
    private ReservationExpiry expiry;

    @Autowired
    private EventPublicationMaintenance maintenance;

    @AfterEach
    void awaitMails() {
        tasks.awaitIdle();
        mails.reset();
    }

    /** Subjects of the mails about the order, but the one that it was paid. */
    private List<String> subjects(String number) {
        tasks.awaitIdle();
        String email = jdbc.sql("SELECT email::text FROM shop.users WHERE id = :id")
                .param("id", buyer.id())
                .query(String.class)
                .single();
        return mails.sentTo(email).stream()
                .map(mail -> mail.subject())
                .filter(subject -> subject.endsWith(number) && !subject.startsWith("Siparişinizi aldık"))
                .toList();
    }

    private static List<String> itemStates(JsonNode refund) {
        return refund.path("items").findValuesAsString("status");
    }

    // --- the money goes back ---

    /** Acceptance criterion 6. */
    @Test
    void anOrderPaidTodayIsCancelled() {
        String number = paid(GOOD_CARD);
        assertThat(stock(variant)).isEqualTo(3);

        JsonNode refund = ok(cancellation(number));

        assertThat(refund.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(refund.path("purpose").asString()).isEqualTo("CANCELLATION");
        assertThat(refund.path("method").asString()).isEqualTo("CANCEL");
        assertThat(refund.path("amount").asString()).isEqualTo("249.00");
        assertThat(refund.path("restock").asBoolean()).isTrue();
        assertThat(refund.path("reason").asString()).isEqualTo("Müşteri vazgeçti");
        assertThat(refund.path("providerRef").asString()).isEqualTo("mock-" + number + "-R1");
        assertThat(refund.path("createdBy").asString()).endsWith("@example.com");
        assertThat(refund.path("items")).isEmpty();
        assertThat(gateway.refundCalls(number + "-R1"))
                .singleElement()
                .asString()
                .startsWith("CANCEL ")
                .endsWith(" 249.00");
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(history(number).getLast()).isEqualTo("PAID>CANCELLED ADMIN other");
        assertThat(stock(variant)).isEqualTo(5);
        assertThat(subjects(number)).containsExactly("Siparişiniz iptal edildi: " + number);

        JsonNode seen = ok(getOrder(number));
        assertThat(seen.path("refundedAt").asString()).isNotEmpty();
        assertThat(seen.path("payment").path("state").asString()).isEqualTo("PAID");
    }

    /** Acceptance criterion 7. */
    @Test
    void anOrderPaidYesterdayIsRefundedItemByItem() {
        String number = threeItems();
        ok(step(number, "preparation"));
        nextDay();

        JsonNode refund = ok(cancellation(number));

        List<String> transactions = transactions(number);
        assertThat(gateway.refundCalls(number + "-R1"))
                .containsExactly(
                        "REFUND " + transactions.get(0) + " 200.00",
                        "REFUND " + transactions.get(1) + " 30.00",
                        "REFUND " + transactions.get(2) + " 49.00");
        assertThat(refund.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(itemStates(refund)).containsOnly("SUCCEEDED").hasSize(3);
        assertThat(refund.path("items")
                        .valueStream()
                        .map(item -> item.path("orderItemId").isNull()))
                .as("shipping is none of the order's items")
                .containsExactly(false, false, true);
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(history(number).getLast()).isEqualTo("PREPARING>CANCELLED ADMIN other");
        assertThat(stock(variant)).isEqualTo(5);
        assertThat(stock(otherVariant)).isEqualTo(5);
    }

    /** One line and free shipping: the provider has charged a single item. */
    @Test
    void anOrderOfASingleItemIsRefunded() {
        variant = variant("100.00", 8);
        inCart(buyer, variant, 8);
        String number = number(placed(checkout(buyer, UUID.randomUUID(), "800.00")));
        pay(number, GOOD_CARD, RIGHT_CODE);
        nextDay();
        gateway.onRefund(number + "-R1", TIMEOUT);

        assertThat(itemStates(ok(cancellation(number)))).containsExactly("UNCLEAR");
        aMinuteLater();
        JsonNode refund = ok(retry(number));

        assertThat(refund.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(refund.path("items"))
                .singleElement()
                .satisfies(
                        item -> assertThat(item.path("orderItemId").asString()).isNotEmpty());
        assertThat(status(number)).isEqualTo("CANCELLED");
    }

    /** Acceptance criterion 8. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aDeliveredOrderIsRefunded(boolean restock) {
        String number = delivered(paid(GOOD_CARD));
        nextDay();

        JsonNode refund = ok(refund(number, restock));

        assertThat(refund.path("purpose").asString()).isEqualTo("RETURN");
        assertThat(refund.path("restock").asBoolean()).isEqualTo(restock);
        assertThat(status(number)).isEqualTo("REFUNDED");
        assertThat(history(number).getLast()).isEqualTo("DELIVERED>REFUNDED ADMIN other");
        assertThat(stock(variant)).isEqualTo(restock ? 5 : 3);
        assertThat(subjects(number)).last().isEqualTo("Siparişiniz iade edildi: " + number);
    }

    /** The order does not wait for the mail server, and the customer is told when it is back. */
    @Test
    void theMailIsNotLost() {
        String number = paid(GOOD_CARD);
        tasks.awaitIdle();
        mails.failWith(new MailSendException("down"));

        ok(cancellation(number));

        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(subjects(number)).isEmpty();
        mails.reset();
        maintenance.retryFailed();
        assertThat(subjects(number)).containsExactly("Siparişiniz iptal edildi: " + number);
    }

    // --- it does not ---

    /** Acceptance criterion 9. */
    @Test
    void aRefusalLeavesTheOrderAsItWas() {
        String number = paid(NEVER_REFUNDED_CARD);

        JsonNode refund = ok(cancellation(number));

        assertThat(refund.path("status").asString()).isEqualTo("FAILED");
        assertThat(refund.path("failureCode").asString()).isEqualTo("REFUSED");
        assertThat(refund.path("providerErrorCode").asString()).isEqualTo("10220");
        assertThat(status(number)).isEqualTo("PAID");
        assertThat(refundOpen(number)).isFalse();
        assertThat(stock(variant)).isEqualTo(3);
        assertThat(subjects(number)).isEmpty();
        assertProblem(retry(number), 409, "REFUND_NOT_OPEN");
        assertProblem(resolve(number, "REFUNDED"), 409, "REFUND_NOT_OPEN");

        // It can be moved on, and cancelled again: on the next day item by item.
        ok(step(number, "preparation"));
        nextDay();
        gateway.onRefund(number + "-R2", ScriptedPaymentGateway.AS_SIMULATED);
        ok(cancellation(number));
        assertThat(refunds(number)).containsExactly("1 CANCEL FAILED REFUSED", "2 REFUND FAILED REFUSED");
        assertThat(gateway.refundCalls(number + "-R2")).hasSize(1);
        gateway.onRefund(number + "-R3", () -> new RefundResult.Refunded("a"), () -> new RefundResult.Refunded("b"));
        ok(cancellation(number));
        assertThat(status(number)).isEqualTo("CANCELLED");
    }

    @Test
    void theBankSaysTomorrow() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", () -> new RefundResult.Refused(RefundFailure.TRY_TOMORROW, "10223"));

        assertThat(ok(cancellation(number)).path("failureCode").asString()).isEqualTo("TRY_TOMORROW");
    }

    /** Acceptance criterion 10. */
    @Test
    void anUnclearAnswerKeepsTheOrderWhereItIs() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);

        JsonNode refund = ok(cancellation(number));

        assertThat(refund.path("status").asString()).isEqualTo("PENDING");
        assertThat(refund.path("completedAt").isNull()).isTrue();
        assertThat(status(number)).isEqualTo("PAID");
        assertThat(stock(variant)).isEqualTo(3);
        assertProblem(cancellation(number), 409, "REFUND_IN_PROGRESS");
        assertProblem(step(number, "preparation"), 409, "REFUND_IN_PROGRESS");
        assertProblem(refund(number, false), 409, "ORDER_INVALID_TRANSITION");
        assertThat(subjects(number)).isEmpty();

        JsonNode order = ok(asAdmin(admin, HttpMethod.GET, "/" + number, null));
        assertThat(order.path("refundOpen").asBoolean()).isTrue();
        assertThat(order.path("refundedAt").isNull()).isTrue();
        // The customer is not told.
        JsonNode seen = ok(getOrder(number));
        assertThat(seen.path("status").asString()).isEqualTo("PAID");
        assertThat(seen.path("refundedAt").isNull()).isTrue();
        assertThat(seen.has("refundOpen")).isFalse();
        assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
    }

    /** Also an adapter that throws in spite of its contract. */
    @Test
    void anExceptionIsUnclear() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", () -> {
            throw new IllegalStateException("x");
        });

        assertThat(ok(cancellation(number)).path("status").asString()).isEqualTo("PENDING");
        assertThat(refundOpen(number)).isTrue();
    }

    /** Acceptance criterion 10: only an admin asks again, however long it takes. */
    @Test
    void noJobAsksForTheMoney() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(cancellation(number));
        nextDay();

        reconciliation.run();
        expiry.run();
        maintenance.retryFailed();

        assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
        assertThat(refunds(number)).containsExactly("1 CANCEL PENDING -");
        assertThat(status(number)).isEqualTo("PAID");
    }

    /** Acceptance criterion 18; the adapter decides what it trusts (IyzicoPaymentGatewayTest). */
    @Test
    void anAnswerThatIsNotTrustedClosesNothing() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", RefundResult.Untrusted::new);

        assertThat(ok(cancellation(number)).path("status").asString()).isEqualTo("PENDING");
        assertThat(status(number)).isEqualTo("PAID");
    }

    // --- trying again ---

    /** Acceptance criterion 11. */
    @Test
    void whatWentBackIsNotAskedForAgain() {
        String number = threeItems();
        nextDay();
        gateway.onRefund(number + "-R1", ScriptedPaymentGateway.AS_SIMULATED, TIMEOUT);

        assertThat(itemStates(ok(cancellation(number)))).containsExactly("SUCCEEDED", "UNCLEAR", "PENDING");
        assertThat(gateway.refundCalls(number + "-R1")).hasSize(2);
        aMinuteLater();
        assertProblem(resolve(number, "NOT_REFUNDED"), 409, "REFUND_PARTLY_DONE");

        JsonNode refund = ok(retry(number));

        assertThat(refund.path("status").asString()).isEqualTo("SUCCEEDED");
        List<String> transactions = transactions(number);
        assertThat(gateway.refundCalls(number + "-R1"))
                .containsExactly(
                        "REFUND " + transactions.get(0) + " 200.00",
                        "REFUND " + transactions.get(1) + " 30.00",
                        "REFUND " + transactions.get(1) + " 30.00",
                        "REFUND " + transactions.get(2) + " 49.00");
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(stock(variant)).isEqualTo(5);
    }

    /** Acceptance criterion 12. */
    @Test
    void aRefusalAfterAnUnclearAnswerLeavesTheRefundOpen() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT, REFUSAL, ScriptedPaymentGateway.AS_SIMULATED);
        ok(cancellation(number));
        aMinuteLater();

        JsonNode refund = ok(retry(number));

        assertThat(refund.path("status").asString()).isEqualTo("PENDING");
        assertThat(refund.path("providerErrorCode").asString()).isEqualTo("10220");
        assertThat(refundOpen(number)).isTrue();

        // Still by the same method on the next day.
        nextDay();
        ok(retry(number));
        assertThat(refunds(number)).containsExactly("1 CANCEL SUCCEEDED -");
        assertThat(status(number)).isEqualTo("CANCELLED");
    }

    /** Acceptance criterion 12: the application stopped before the answer was there. */
    @Test
    void aRequestInterruptedByACrashCountsAsSent() {
        String number = threeItems();
        nextDay();
        gateway.onRefund(
                number + "-R1",
                () -> {
                    throw new OutOfMemoryError("crash");
                },
                REFUSAL);
        assertThat(cancellation(number)).hasStatus(500);

        JsonNode left = ok(payments(number)).path("refunds").get(0);
        assertThat(left.path("status").asString()).isEqualTo("PENDING");
        assertThat(itemStates(left)).containsExactly("UNCLEAR", "PENDING", "PENDING");
        assertThat(refundOpen(number)).isTrue();

        // The refusal may mean that the money is already back.
        aMinuteLater();
        JsonNode refund = ok(retry(number));
        assertThat(refund.path("status").asString()).isEqualTo("PENDING");
        assertThat(itemStates(refund)).containsExactly("UNCLEAR", "PENDING", "PENDING");
    }

    /** Acceptance criterion 13. */
    @Test
    void anAdminSaysHowItEnded() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(cancellation(number));
        assertProblem(resolve(number, "REFUNDED"), 409, "REFUND_IN_PROGRESS");
        assertProblem(retry(number), 409, "REFUND_IN_PROGRESS");
        aMinuteLater();

        JsonNode refund = ok(resolve(number, "REFUNDED"));

        assertThat(refund.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(refund.path("resolvedBy").asString()).endsWith("@example.com");
        assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(stock(variant)).isEqualTo(5);
        assertThat(subjects(number)).containsExactly("Siparişiniz iptal edildi: " + number);
    }

    /** Acceptance criterion 13. */
    @Test
    void anAdminSaysThatNoMoneyWentBack() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(cancellation(number));
        aMinuteLater();

        JsonNode refund = ok(resolve(number, "NOT_REFUNDED"));

        assertThat(refund.path("failureCode").asString()).isEqualTo("MARKED_NOT_REFUNDED");
        assertThat(status(number)).isEqualTo("PAID");
        assertThat(stock(variant)).isEqualTo(3);
        ok(step(number, "preparation"));
        ok(cancellation(number));
        assertThat(refunds(number)).containsExactly("1 CANCEL FAILED MARKED_NOT_REFUNDED", "2 CANCEL SUCCEEDED -");
    }

    // --- who and what ---

    /** Acceptance criterion 16. */
    @Test
    void theOrderOfADeletedAccountIsRefunded() {
        String number = paid(GOOD_CARD);
        tasks.awaitIdle();
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", buyer.id())
                .update();

        ok(cancellation(number));

        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(subjects(number)).isEmpty();
        assertThat(jdbc.sql("""
                        SELECT p.status FROM shop.event_publication p
                        JOIN shop.orders o ON p.serialized_event::jsonb ->> 'orderId' = o.id::text
                        WHERE o.order_number = :number
                        """).param("number", number).query(String.class).list())
                .as("the mails nobody gets are no failures")
                .isNotEmpty()
                .containsOnly("COMPLETED");
    }

    /** Spec §5.3: a ban does not keep the customer's money. */
    @Test
    void theOrderOfABannedAccountIsRefunded() {
        String number = paid(GOOD_CARD);
        tasks.awaitIdle();
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", buyer.id())
                .update();

        ok(cancellation(number));

        assertThat(status(number)).isEqualTo("CANCELLED");
        assertThat(stock(variant)).isEqualTo(5);
        assertThat(subjects(number)).containsExactly("Siparişiniz iptal edildi: " + number);
    }

    /** Acceptance criterion 17. */
    @Test
    void onlyTheProviderThatTookTheMoneyGivesItBack() {
        String number = paid(GOOD_CARD);
        jdbc.sql("UPDATE shop.payments SET provider = 'IYZICO' WHERE conversation_id = :id")
                .param("id", number + "-1")
                .update();

        assertProblem(cancellation(number), 409, "REFUND_PROVIDER_MISMATCH");

        assertThat(refunds(number)).isEmpty();
        assertThat(refundOpen(number)).isFalse();
        assertThat(logs(number)).isEmpty();
    }

    /** Acceptance criterion 17: the provider was exchanged while a refund was open. */
    @Test
    void anotherProviderIsNotAskedAgain() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(cancellation(number));
        aMinuteLater();
        jdbc.sql("UPDATE shop.payments SET provider = 'IYZICO' WHERE conversation_id = :id")
                .param("id", number + "-1")
                .update();

        assertProblem(retry(number), 409, "REFUND_PROVIDER_MISMATCH");

        assertThat(gateway.refundCalls(number + "-R1")).hasSize(1);
        // The admin can still look it up and say how it ended.
        ok(resolve(number, "REFUNDED"));
        assertThat(status(number)).isEqualTo("CANCELLED");
    }

    /** Part of acceptance criterion 2. */
    @Test
    void onlyInTheRightState() {
        String unpaid = order();
        assertProblem(cancellation(unpaid), 409, "ORDER_INVALID_TRANSITION");
        pay(unpaid, GOOD_CARD, RIGHT_CODE);
        assertProblem(refund(unpaid, true), 409, "ORDER_INVALID_TRANSITION");
        ok(step(unpaid, "preparation"));
        ok(asAdmin(admin, HttpMethod.POST, "/" + unpaid + "/shipment", "{}"));
        assertProblem(cancellation(unpaid), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(refund(unpaid, true), 409, "ORDER_INVALID_TRANSITION");
        ok(step(unpaid, "delivery"));
        assertProblem(cancellation(unpaid), 409, "ORDER_INVALID_TRANSITION");
        ok(refund(unpaid, true));
        assertProblem(refund(unpaid, true), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(cancellation("KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(retry("KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(payments("KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void validation() {
        String path = "/KV-2026-000001";
        assertFieldErrors(
                asAdmin(admin, HttpMethod.POST, path + "/cancellation", "{\"reason\":\"  ab  \"}"),
                tuple("reason", "Size"));
        assertFieldErrors(
                asAdmin(admin, HttpMethod.POST, path + "/cancellation", "{\"reason\":\"" + "a".repeat(501) + "\"}"),
                tuple("reason", "Size"));
        assertFieldErrors(
                asAdmin(admin, HttpMethod.POST, path + "/cancellation", "{\"reason\":\"abc\\u0000\"}"),
                tuple("reason", "REASON_INVALID_CHARACTERS"));
        assertFieldErrors(
                asAdmin(admin, HttpMethod.POST, path + "/refund", "{\"reason\":\"abc\\nd\"}"),
                tuple("reason", "REASON_INVALID_CHARACTERS"),
                tuple("restock", "NotNull"));
        assertFieldErrors(
                asAdmin(admin, HttpMethod.POST, path + "/refund/resolution", "{}"), tuple("outcome", "NotNull"));
        assertProblem(resolve("KV-2026-000001", "MAYBE"), 400, "VALIDATION_FAILED");
    }

    /** Acceptance criteria 22 and 28. */
    @Test
    void onlyAdminsWhoStillAreOnes() {
        String number = paid(GOOD_CARD);
        UUID banned = newAdmin();
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", banned)
                .update();
        UUID demoted = buyer().id();
        String reason = "{\"reason\":\"abc\",\"restock\":true}";

        for (String path : List.of("/cancellation", "/refund", "/refund/retry", "/refund/resolution")) {
            String body = path.endsWith("resolution") ? "{\"outcome\":\"REFUNDED\"}" : reason;
            String sent = path.endsWith("retry") ? null : body;
            assertProblem(asAdmin(banned, HttpMethod.POST, "/" + number + path, sent), 403, "AUTH_ACCOUNT_DISABLED");
            assertProblem(asAdmin(demoted, HttpMethod.POST, "/" + number + path, sent), 403, "AUTH_ACCESS_DENIED");
            assertDenied(HttpMethod.POST, "/" + number + path, body);
        }
        assertDenied(HttpMethod.GET, "/" + number + "/payments", null);

        assertThat(refunds(number)).isEmpty();
        assertThat(logs(number)).isEmpty();
    }

    /** For guests, customers and admins with another permission. */
    private void assertDenied(HttpMethod method, String path, String body) {
        assertProblem(send(method, path, body, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(send(method, path, body, token(buyer.id())), 403, "AUTH_ACCESS_DENIED");
        assertProblem(send(method, path, body, token(admin, Permissions.CATALOG_WRITE)), 403, "AUTH_ACCESS_DENIED");
    }

    private MvcTestResult send(HttpMethod method, String path, String body, String token) {
        var request = mvc.method(method).uri(ADMIN_ORDERS + path);
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    // --- what is kept ---

    /** Acceptance criterion 26, and the actions of spec §5.5. */
    @Test
    void everyActionIsLoggedWithoutItsReason() {
        String number = paid(GOOD_CARD);
        gateway.onRefund(number + "-R1", REFUSAL);
        gateway.onRefund(number + "-R2", TIMEOUT, TIMEOUT);
        ok(cancellation(number));
        ok(cancellation(number));
        aMinuteLater();
        ok(retry(number));
        aMinuteLater();
        ok(resolve(number, "REFUNDED"));

        assertThat(logs(number).stream().map(log -> log.substring(0, log.indexOf(' '))))
                .containsExactly(
                        "REFUND_STARTED",
                        "REFUND_FAILED",
                        "REFUND_STARTED",
                        "REFUND_RETRIED",
                        "REFUND_RESOLVED",
                        "ORDER_CANCELLED");
        assertThat(logs(number).get(0))
                .contains("\"amount\": \"249.00\"", "\"method\": \"CANCEL\"", "\"purpose\": \"CANCELLATION\"");
        assertThat(logs(number).get(1)).contains("\"failureCode\": \"REFUSED\"");
        assertThat(logs(number)).noneMatch(log -> log.contains("vazgeçti"));
    }

    @Test
    void theMoneyOfAnOrder() {
        String number = order();
        assertThat(ok(payments(number)).path("payments")).isEmpty();
        pay(number, NO_FUNDS_CARD, RIGHT_CODE);
        pay(number, GOOD_CARD, RIGHT_CODE);
        gateway.onRefund(number + "-R1", REFUSAL);
        ok(cancellation(number));
        nextDay();
        ok(cancellation(number));

        JsonNode money = ok(payments(number));

        JsonNode failed = money.path("payments").get(0);
        assertThat(failed.path("attemptNo").asInt()).isEqualTo(1);
        assertThat(failed.path("status").asString()).isEqualTo("FAILED");
        assertThat(failed.path("failureCode").asString()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(failed.path("providerErrorCode").asString()).isEqualTo("10051");
        assertThat(failed.path("cardLast4").asString()).isEqualTo("1129");
        JsonNode paid = money.path("payments").get(1);
        assertThat(paid.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(paid.path("amount").asString()).isEqualTo("249.00");
        assertThat(paid.path("provider").asString()).isEqualTo("MOCK");
        assertThat(paid.path("providerPaymentId").asString()).isNotEmpty();
        assertThat(paid.path("completedAt").asString()).isNotEmpty();
        assertThat(money.path("refunds").findValuesAsString("refundNo")).containsExactly("1", "2");
        JsonNode items = money.path("refunds").get(1).path("items");
        assertThat(items.findValuesAsString("amount")).containsExactly("200.00", "49.00");
        JsonNode order = ok(asAdmin(admin, HttpMethod.GET, "/" + number, null));
        assertThat(items.get(0).path("orderItemId").asString())
                .isEqualTo(order.path("items").get(0).path("id").asString());
        assertThat(order.path("refundedAt").asString()).isNotEmpty();
        assertThat(order.path("refundOpen").asBoolean()).isFalse();
    }
}
