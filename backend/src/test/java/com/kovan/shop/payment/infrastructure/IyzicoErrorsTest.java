package com.kovan.shop.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.payment.domain.RefundFailure;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Spec F4 §7.2, F5 §5.3. */
class IyzicoErrorsTest {

    @ParameterizedTest
    @CsvSource({
        "10051, INSUFFICIENT_FUNDS",
        "10054, CARD_EXPIRED",
        "10084, CVC_INVALID",
        "10057, CARD_NOT_PERMITTED",
        "10058, CARD_NOT_PERMITTED",
        "10093, CARD_NOT_PERMITTED",
        "10005, CARD_DECLINED",
        "10012, CARD_DECLINED",
        "10034, CARD_DECLINED",
        "10041, CARD_DECLINED",
        "10043, CARD_DECLINED",
        "10999, CARD_DECLINED",
        "6001, CARD_DECLINED",
        "5099, THREEDS_FAILED"
    })
    void refusals(String code, PaymentFailure failure) {
        assertThat(IyzicoErrors.refusal(code)).contains(failure);
    }

    @ParameterizedTest
    @CsvSource({"10223, TRY_TOMORROW", "10237, NOT_REFUNDABLE", "10220, REFUSED", "10246, REFUSED", "5086, REFUSED"})
    void refundRefusals(String code, RefundFailure failure) {
        assertThat(IyzicoErrors.refundRefusal(code)).contains(failure);
    }

    /** The money may have gone back, by this request or by an earlier one (8514, 5088, 5093). Or nobody knows the code. */
    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {
                "10202", "10204", "10214", "10219", "10240", "10241", "10242", "10245", "8514", "5088", "5093", "1",
                "2", "11", "99999", "100510"
            })
    void unclearRefunds(String code) {
        assertThat(IyzicoErrors.refundRefusal(code)).isEmpty();
    }

    /** Timeouts and system errors behind iyzico: the card may have been charged. And errors of our own request. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"10202", "10204", "10214", "10219", "10240", "10241", "10242", "1", "11", "5087", "100510"})
    void everythingElseIsUnclear(String code) {
        assertThat(IyzicoErrors.refusal(code)).isEmpty();
    }
}
