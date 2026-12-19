package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.ordering.application.ReservationExpiry;
import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.PaymentReconciliation;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Payments whose charge was left open (spec F4 §5.5). Acceptance criterion 14. */
@ExtendWith(OutputCaptureExtension.class)
class PaymentReconciliationTest extends PaymentApiTest {

    @Autowired
    private PaymentReconciliation reconciliation;

    @Autowired
    private ReservationExpiry expiry;

    /** The provider charged the card, or did not, and its answer got lost. */
    private String openPayment(String card) {
        String number = order();
        String paymentId = started(number, card);
        gateway.loseAnswer(number + "-1");
        assertResultPage(callback(bankAnswer(paymentId, RIGHT_CODE)), number);
        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");
        return number;
    }

    /** Neither charged nor declined: the provider never got the order to charge. */
    private String neverRequested() {
        String number = order();
        gateway.onAuthorize(number + "-1", () -> new CaptureResult.Open("timeout"));
        pay(number, GOOD_CARD, RIGHT_CODE);
        return number;
    }

    @Test
    void aChargedPaymentIsPaidEvenAfterTheTimeToPay() {
        String number = openPayment(GOOD_CARD);
        clock.advance(Duration.ofMinutes(20));
        expiry.run();

        reconciliation.run();

        assertThat(status(number)).isEqualTo("PAID");
        assertThat(attempts(number)).containsExactly("1 SUCCEEDED -");
        assertThat(stock(variant)).isEqualTo(3);
        assertThat(cartQuantity(buyer, variant)).isZero();
        assertThat(gateway.charges(number + "-1")).isEqualTo(1);
    }

    /** Acceptance criterion 19 of spec F5: the ban came while the bank was deciding. */
    @Test
    void aChargedPaymentOfABannedAccountIsPaid() {
        String number = openPayment(GOOD_CARD);
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", buyer.id())
                .update();
        clock.advance(Duration.ofMinutes(2));

        reconciliation.run();

        assertThat(status(number)).isEqualTo("PAID");
        assertThat(stock(variant)).isEqualTo(3);
    }

    @Test
    void aDeclinedPaymentMakesTheOrderPayableAgain() {
        String number = openPayment(NO_FUNDS_CARD);
        clock.advance(Duration.ofMinutes(2));

        reconciliation.run();

        assertThat(payment(number)).isEqualTo("AWAITING INSUFFICIENT_FUNDS");
        pay(number, GOOD_CARD, RIGHT_CODE);
        assertThat(status(number)).isEqualTo("PAID");
    }

    @Test
    void aDeclinedPaymentAfterTheTimeToPayLetsTheOrderExpire() {
        String number = openPayment(NO_FUNDS_CARD);
        clock.advance(Duration.ofMinutes(20));

        reconciliation.run();
        expiry.run();

        assertThat(status(number)).isEqualTo("EXPIRED");
        assertThat(stock(variant)).isEqualTo(5);
    }

    /** The answer to the charge is still on its way. */
    @Test
    void aFreshPaymentIsLeftToItsOwnAnswer() {
        String number = openPayment(GOOD_CARD);
        clock.advance(Duration.ofSeconds(55));

        reconciliation.run();

        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");
    }

    @Test
    void aChargeThatNeverArrivedFailsAfterTenMinutes() {
        String number = neverRequested();

        clock.advance(Duration.ofMinutes(9));
        reconciliation.run();
        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");

        clock.advance(Duration.ofMinutes(2));
        reconciliation.run();
        assertThat(attempts(number)).containsExactly("1 FAILED PROVIDER_UNAVAILABLE");
        assertThat(payment(number)).isEqualTo("AWAITING -");
        assertThat(gateway.charges(number + "-1")).isEqualTo(1);
        pay(number, GOOD_CARD, RIGHT_CODE);
        assertThat(status(number)).isEqualTo("PAID");
    }

    /** Never closed by a guess, however long it takes; somebody has to hear of it. */
    @Test
    void anOpenResultStaysOpenAndIsReported(CapturedOutput output) {
        String number = neverRequested();
        gateway.onRetrieve(number + "-1", () -> new CaptureResult.Open("under review"));
        String alarm = "Payment " + number + "-1: result open since";

        clock.advance(Duration.ofMinutes(59));
        reconciliation.run();
        assertThat(output).doesNotContain(alarm);

        clock.advance(Duration.ofMinutes(2));
        reconciliation.run();
        assertThat(output).contains(alarm);
        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");
        assertThat(capturing(number)).isTrue();
    }

    @Test
    void aPaymentThatFailsToSettleDoesNotStopTheOthers() {
        String broken = neverRequested();
        gateway.onRetrieve(broken + "-1", () -> {
            throw new IllegalStateException("bug");
        });
        buyer = buyer();
        String declined = neverRequested();
        gateway.onRetrieve(declined + "-1", () -> new CaptureResult.Declined(PaymentFailure.CARD_DECLINED, "10005"));
        clock.advance(Duration.ofMinutes(2));

        reconciliation.run();

        assertThat(attempts(broken)).containsExactly("1 AUTHORIZING -");
        assertThat(attempts(declined)).containsExactly("1 FAILED CARD_DECLINED");
    }

    /** After a switch of the provider, or in another environment with the same database. */
    @Test
    void paymentsOfAnotherProviderAreLeftAlone() {
        String number = neverRequested();
        jdbc.sql("UPDATE shop.payments SET provider = 'IYZICO' WHERE conversation_id = :id")
                .param("id", number + "-1")
                .update();
        clock.advance(Duration.ofMinutes(30));

        reconciliation.run();

        assertThat(attempts(number)).containsExactly("1 AUTHORIZING -");
    }
}
