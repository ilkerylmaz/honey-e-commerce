package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.application.ThreeDsSimulator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The simulated bank (spec F4 §8.1). */
class MockBankPageTest extends PaymentApiTest {

    private MvcTestResult page(String paymentId) {
        return mvc.get()
                .uri(ThreeDsSimulator.PAGE_PATH)
                .param("paymentId", paymentId)
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .exchange();
    }

    @Test
    void showsWhatIsPaidAndTheLastDigitsOfTheCard() {
        String number = order();

        MvcTestResult page = page(started(number, GOOD_CARD));

        assertThat(page).hasStatusOk().hasContentTypeCompatibleWith(MediaType.TEXT_HTML);
        assertThat(text(page)).contains(number, "₺249.00", "**** 0008").doesNotContain(GOOD_CARD);
    }

    @Test
    void sendsTheCustomerBackWithSignedFields() {
        String number = order();
        String paymentId = started(number, GOOD_CARD);

        assertThat(bankAnswer(paymentId, " " + RIGHT_CODE + " "))
                .containsEntry("status", "success")
                .containsEntry("mdStatus", "1")
                .containsEntry("paymentId", paymentId)
                .containsEntry("conversationId", number + "-1")
                .containsKey("signature");
        // Like iyzico, which does not name the payment then.
        Map<String, String> refused = bankAnswer(paymentId, "1");
        assertThat(refused).containsEntry("status", "failure").containsEntry("mdStatus", "0");
        assertThat(refused).containsEntry("paymentId", "");
    }

    @Test
    void knowsNoOtherPayments() {
        MvcTestResult page = page("<script>alert(1)</script>");

        assertThat(page).hasStatus(404);
        assertThat(text(page)).doesNotContain("alert");
        assertThat(mvc.post()
                        .uri(ThreeDsSimulator.PAGE_PATH)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("paymentId", "1"))
                .hasStatus(404);
    }
}
