package com.kovan.shop.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.ordering.RefundPurpose;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

/** How a refund ends, derived from what the provider said (spec F5 §5.3). */
class RefundTest {

    private static final Instant PAID = Instant.parse("2026-12-16T10:00:00Z");
    private static final Instant TODAY = PAID.plus(Duration.ofHours(1));
    private static final Instant TOMORROW = PAID.plus(Duration.ofDays(1));
    private static final UUID ADMIN = UUID.randomUUID();

    private static Payment payment(Instant paidAt) {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "KV-2026-000001",
                1,
                PaymentProvider.MOCK,
                new BigDecimal("249.00"),
                "TRY",
                UUID.randomUUID(),
                "0008",
                paidAt);
        payment.awaitThreeDs("77", paidAt);
        payment.authorize(paidAt);
        payment.succeed("MASTER_CARD", null, paidAt);
        // Not in the order of their numbers, and one item was free.
        payment.charged(null, "10", new BigDecimal("49.00"));
        payment.charged(UUID.randomUUID(), "8", new BigDecimal("150.00"));
        payment.charged(UUID.randomUUID(), "9", new BigDecimal("50.00"));
        payment.charged(UUID.randomUUID(), "7", BigDecimal.ZERO);
        return payment;
    }

    /** With ids, as after saving it. */
    private static Refund refund(Instant now) {
        Refund refund = new Refund(payment(PAID), 2, RefundPurpose.CANCELLATION, false, "reason", ADMIN, now);
        refund.getItems().forEach(item -> ReflectionTestUtils.setField(item, "id", UUID.randomUUID()));
        return refund;
    }

    private static String items(Refund refund) {
        return String.join(
                " ",
                refund.getItems().stream().map(item -> item.getStatus().name()).toList());
    }

    /** Istanbul is three hours ahead of UTC. */
    @ParameterizedTest
    @CsvSource({
        "2026-12-16T10:00:00Z, 2026-12-16T10:05:00Z, CANCEL",
        "2026-12-15T21:00:00Z, 2026-12-16T20:59:59Z, CANCEL",
        "2026-12-16T20:59:59Z, 2026-12-16T21:00:00Z, REFUND",
        "2026-12-16T10:00:00Z, 2027-12-16T10:00:00Z, REFUND"
    })
    void thePaymentIsOnlyCancelledOnItsDay(Instant paidAt, Instant now, RefundMethod method) {
        Refund refund = new Refund(payment(paidAt), 1, RefundPurpose.RETURN, false, "reason", ADMIN, now);

        assertThat(refund.getMethod()).isEqualTo(method);
        assertThat(refund.getItems()).hasSize(method == RefundMethod.CANCEL ? 0 : 3);
    }

    @Test
    void aNewRefund() {
        Refund refund = refund(TOMORROW);

        assertThat(refund.getConversationId()).isEqualTo("KV-2026-000001-R2");
        assertThat(refund.getAmount()).isEqualByComparingTo("249.00");
        assertThat(refund.isRestock())
                .as("a cancellation always gives the stock back")
                .isTrue();
        assertThat(refund.getItems().stream().map(RefundItem::getProviderTransactionId))
                .containsExactly("8", "9", "10");
    }

    @Test
    void onlyMoneyThatWasTakenCanGoBack() {
        Payment open = new Payment(
                UUID.randomUUID(),
                "KV-2026-000001",
                1,
                PaymentProvider.MOCK,
                BigDecimal.TEN,
                "TRY",
                UUID.randomUUID(),
                "0008",
                PAID);
        Payment incomplete = payment(PAID);
        incomplete.charged(null, "11", BigDecimal.ONE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Refund(open, 1, RefundPurpose.RETURN, false, "reason", ADMIN, TODAY));
        assertThatIllegalStateException()
                .isThrownBy(() -> new Refund(incomplete, 1, RefundPurpose.RETURN, false, "reason", ADMIN, TOMORROW));
    }

    @Test
    void oneRequestCancelsAll() {
        Refund refund = refund(TODAY);

        RefundCall call = refund.nextCall(TODAY);

        assertThat(call.itemId()).isNull();
        assertThat(call.amount()).isEqualByComparingTo("249.00");
        assertThat(call.repeated()).isFalse();
        refund.succeeded(call, "x".repeat(70), TODAY);
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(refund.getProviderRef()).hasSize(64);
        assertThat(refund.getCompletedAt()).isEqualTo(TODAY);
        assertThatIllegalStateException().isThrownBy(() -> refund.retry(TOMORROW));
    }

    @Test
    void aRefusedCancellationHasFailed() {
        Refund refund = refund(TODAY);

        refund.refused(refund.nextCall(TODAY), RefundFailure.REFUSED, "10220", TODAY);

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.FAILED);
        assertThat(refund.getFailure()).isEqualTo(RefundFailure.REFUSED);
        assertThat(refund.getProviderErrorCode()).isEqualTo("10220");
    }

    /** The refusal may come from the success of the first request. */
    @Test
    void aRefusalAfterAnUnclearCancellationIsUnclear() {
        Refund refund = refund(TODAY);
        refund.unclear(refund.nextCall(TODAY), null);

        RefundCall again = refund.retry(TOMORROW);
        assertThat(again.repeated()).isTrue();
        assertThat(again.itemId()).as("still by the same method").isNull();
        refund.refused(again, RefundFailure.REFUSED, "10220", TOMORROW);

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(refund.getProviderErrorCode()).isEqualTo("10220");
        refund.succeeded(refund.retry(TOMORROW), null, TOMORROW);
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.SUCCEEDED);
    }

    @Test
    void itemByItem() {
        Refund refund = refund(TOMORROW);

        for (String transaction : new String[] {"8", "9", "10"}) {
            assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
            RefundCall call = refund.nextCall(TOMORROW);
            assertThat(call.providerTransactionId()).isEqualTo(transaction);
            assertThat(call.repeated()).isFalse();
            refund.succeeded(call, "ref " + transaction, TOMORROW);
        }

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(refund.getItems().stream().map(RefundItem::getProviderRef))
                .containsExactly("ref 8", "ref 9", "ref 10");
    }

    @Test
    void aRefusedFirstItemEndsTheRefund() {
        Refund refund = refund(TOMORROW);

        refund.refused(refund.nextCall(TOMORROW), RefundFailure.NOT_REFUNDABLE, "10237", TOMORROW);

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.FAILED);
        assertThat(items(refund)).isEqualTo("FAILED PENDING PENDING");
    }

    /** A part went back, so the order can not go on as if nothing had happened. */
    @Test
    void aRefusedLaterItemLeavesItOpen() {
        Refund refund = refund(TOMORROW);
        refund.succeeded(refund.nextCall(TOMORROW), null, TOMORROW);

        refund.refused(refund.nextCall(TOMORROW), RefundFailure.REFUSED, "10220", TOMORROW);

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(refund.getFailure()).isNull();
        assertThat(items(refund)).isEqualTo("SUCCEEDED FAILED PENDING");
        RefundCall again = refund.retry(TOMORROW);
        assertThat(again.providerTransactionId()).isEqualTo("9");
        assertThat(again.repeated()).as("the refusal was clear").isFalse();
        assertThatThrownBy(() -> refund.resolve(false, ADMIN, TOMORROW))
                .isInstanceOfSatisfying(
                        DomainException.class, ex -> assertThat(ex.code()).isEqualTo("REFUND_PARTLY_DONE"));
        refund.resolve(true, ADMIN, TOMORROW);
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(refund.getResolvedBy()).isEqualTo(ADMIN);
    }

    /** Acceptance criterion 12: the application stopped after sending the request. */
    @Test
    void aRequestWithoutAnAnswerIsUnclear() {
        Refund refund = refund(TOMORROW);
        refund.nextCall(TOMORROW);

        assertThat(items(refund)).isEqualTo("UNCLEAR PENDING PENDING");
        RefundCall again = refund.retry(TOMORROW.plusSeconds(60));
        assertThat(again.repeated()).isTrue();
        refund.refused(again, RefundFailure.REFUSED, "10245", TOMORROW);
        assertThat(items(refund)).isEqualTo("UNCLEAR PENDING PENDING");
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
    }

    /** The answer to a request that somebody has repeated since: its refusal says nothing about the second one. */
    @Test
    void aLateAnswerOnlyCountsIfItIsGood() {
        Refund refund = refund(TOMORROW);
        RefundCall first = refund.nextCall(TOMORROW);
        RefundCall second = refund.retry(TOMORROW.plusSeconds(60));

        assertThat(refund.isLatest(first)).isFalse();
        assertThat(refund.isLatest(second)).isTrue();
        refund.refused(first, RefundFailure.REFUSED, "10220", TOMORROW);
        refund.unclear(first, "10219");
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(refund.getProviderErrorCode()).isNull();

        refund.succeeded(first, "late", TOMORROW);
        assertThat(items(refund)).isEqualTo("SUCCEEDED PENDING PENDING");

        // The second request is refused because the money is already back: that stays known.
        refund.refused(second, RefundFailure.REFUSED, "10245", TOMORROW);
        refund.unclear(second, "10219");
        assertThat(items(refund)).isEqualTo("SUCCEEDED PENDING PENDING");
        assertThatThrownBy(() -> refund.resolve(false, UUID.randomUUID(), TOMORROW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aRequestIsUnderWayForAMinute() {
        Refund refund = refund(TODAY);
        refund.nextCall(TODAY);

        assertThat(refund.isBusy(TODAY.plusSeconds(59))).isTrue();
        assertThat(refund.isBusy(TODAY.plusSeconds(60))).isFalse();
    }
}
