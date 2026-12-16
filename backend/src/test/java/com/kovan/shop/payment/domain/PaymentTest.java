package com.kovan.shop.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.kovan.shop.ordering.PaymentFailure;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** The states of an attempt (spec F4 §5.3). */
class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    /** Every transition there is; all others are refused. */
    @ParameterizedTest
    @CsvSource({
        "INITIATED, THREEDS_PENDING FAILED",
        "THREEDS_PENDING, AUTHORIZING FAILED",
        "AUTHORIZING, SUCCEEDED FAILED",
        "SUCCEEDED, ''",
        "FAILED, ''"
    })
    void transitions(PaymentStatus from, String allowed) {
        for (PaymentStatus to : PaymentStatus.values()) {
            assertThat(from.canTransitionTo(to))
                    .as("%s to %s", from, to)
                    .isEqualTo(List.of(allowed.split(" ")).contains(to.name()));
        }
    }

    @Test
    void nothingIsChargedWithoutTheBank() {
        Payment payment = payment();

        assertThatIllegalStateException().isThrownBy(() -> payment.authorize(NOW));
        assertThatIllegalStateException().isThrownBy(() -> payment.succeed("VISA", null, NOW));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INITIATED);
    }

    @Test
    void aFinishedPaymentStaysAsItIs() {
        Payment payment = payment();
        payment.awaitThreeDs("77", NOW);
        payment.authorize(NOW);
        payment.succeed("VISA", null, NOW);

        assertThatIllegalStateException().isThrownBy(() -> payment.fail(FailureCode.CARD_DECLINED, null, NOW));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.getFailureCode()).isNull();
    }

    @Test
    void theConversationIdHasTheOrderNumber() {
        assertThat(payment().getConversationId()).isEqualTo("KV-2026-000001-12");
        assertThat(Payment.orderNumber("KV-2026-000001-12")).isEqualTo("KV-2026-000001");
    }

    @ParameterizedTest
    @EnumSource(PaymentFailure.class)
    void everyFailureTheCustomerLearnsOfHasACode(PaymentFailure failure) {
        assertThat(FailureCode.of(failure).shownToCustomer()).isEqualTo(failure);
    }

    private static Payment payment() {
        return new Payment(
                UUID.randomUUID(),
                "KV-2026-000001",
                12,
                PaymentProvider.MOCK,
                new BigDecimal("10.00"),
                "TRY",
                UUID.randomUUID(),
                "0008",
                NOW);
    }
}
