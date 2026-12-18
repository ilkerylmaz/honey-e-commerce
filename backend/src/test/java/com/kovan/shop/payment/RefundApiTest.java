package com.kovan.shop.payment;

import com.kovan.shop.common.domain.ShopTime;
import com.kovan.shop.payment.application.RefundResult;
import com.kovan.shop.payment.domain.RefundFailure;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Cancels and takes back orders that were paid by the simulated provider. Starts at noon in Istanbul. */
abstract class RefundApiTest extends PaymentApiTest {

    /** Can be charged, but the bank does not give the money back. */
    static final String NEVER_REFUNDED_CARD = "5406670000000009";

    static final String REASON = "{\"reason\":\"Müşteri vazgeçti\"}";

    static final Supplier<RefundResult> TIMEOUT = () -> new RefundResult.Unclear("timeout", null);

    static final Supplier<RefundResult> REFUSAL = () -> new RefundResult.Refused(RefundFailure.REFUSED, "10220");

    UUID admin;

    /** The second one of {@link #threeItems()}. */
    UUID otherVariant;

    @BeforeEach
    void startAtNoon() {
        admin = newAdmin();
        ZonedDateTime now = clock.instant().atZone(ShopTime.ZONE);
        ZonedDateTime noon = now.with(LocalTime.NOON);
        clock.advance(Duration.between(now, noon.isAfter(now) ? noon : noon.plusDays(1)));
    }

    // --- orders ---

    /** 2 pieces and shipping for 249.00, 3 left in stock. */
    String paid(String card) {
        String number = order();
        pay(number, card, RIGHT_CODE);
        return number;
    }

    /** 200.00, 30.00 and shipping; 3 and 4 left in stock. */
    String threeItems() {
        variant = variant("100.00", 5);
        otherVariant = variant("30.00", 5);
        inCart(buyer, variant, 2);
        inCart(buyer, otherVariant, 1);
        String number = number(placed(checkout(buyer, UUID.randomUUID(), "279.00")));
        pay(number, GOOD_CARD, RIGHT_CODE);
        return number;
    }

    String delivered(String number) {
        ok(step(number, "preparation"));
        ok(asAdmin(admin, HttpMethod.POST, "/" + number + "/shipment", "{}"));
        ok(step(number, "delivery"));
        return number;
    }

    void nextDay() {
        clock.advance(Duration.ofDays(1));
    }

    void aMinuteLater() {
        clock.advance(Duration.ofMinutes(1));
    }

    // --- requests ---

    MvcTestResult step(String number, String step) {
        return asAdmin(admin, HttpMethod.POST, "/" + number + "/" + step, null);
    }

    MvcTestResult cancellation(String number) {
        return asAdmin(admin, HttpMethod.POST, "/" + number + "/cancellation", REASON);
    }

    MvcTestResult refund(String number, boolean restock) {
        return asAdmin(
                admin,
                HttpMethod.POST,
                "/" + number + "/refund",
                "{\"reason\":\"Kavanoz kırık\",\"restock\":" + restock + "}");
    }

    MvcTestResult retry(String number) {
        return step(number, "refund/retry");
    }

    MvcTestResult resolve(String number, String outcome) {
        return asAdmin(
                admin, HttpMethod.POST, "/" + number + "/refund/resolution", "{\"outcome\":\"" + outcome + "\"}");
    }

    MvcTestResult payments(String number) {
        return asAdmin(admin, HttpMethod.GET, "/" + number + "/payments", null);
    }

    // --- state ---

    /** "no method status failure", oldest first; "-" for no failure. */
    List<String> refunds(String number) {
        return jdbc.sql("""
                        SELECT r.refund_no || ' ' || r.method || ' ' || r.status || ' ' || COALESCE(r.failure_code, '-')
                        FROM shop.refunds r JOIN shop.payments p ON p.id = r.payment_id
                        JOIN shop.orders o ON o.id = p.order_id
                        WHERE o.order_number = :number ORDER BY r.refund_no
                        """).param("number", number).query(String.class).list();
    }

    boolean refundOpen(String number) {
        return jdbc.sql("SELECT refund_started_at IS NOT NULL FROM shop.orders WHERE order_number = :number")
                .param("number", number)
                .query(Boolean.class)
                .single();
    }

    /** The provider's numbers of what was charged: the items by price, the highest first, shipping last. */
    List<String> transactions(String number) {
        return jdbc.sql("""
                        SELECT t.provider_transaction_id FROM shop.payment_transactions t
                        JOIN shop.payments p ON p.id = t.payment_id JOIN shop.orders o ON o.id = p.order_id
                        WHERE o.order_number = :number ORDER BY t.provider_transaction_id
                        """).param("number", number).query(String.class).list();
    }
}
