package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Acceptance criterion 22: what becomes of the orders of a deleted account (spec F4 §8). */
class OrderAccountDeletionTest extends OrderingApiTest {

    private static final String PASSWORD = "Bal-Kovani-2026!";

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID variant;

    @BeforeEach
    void fillCart() {
        jdbc.sql("UPDATE shop.users SET password_hash = :hash WHERE id = :id")
                .param("hash", passwordEncoder.encode(PASSWORD))
                .param("id", buyer.id())
                .update();
        variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
    }

    @Test
    void cancelsTheUnpaidOrderAndKeepsTheOthers() {
        String paid = number(placed(checkout("149.00")));
        markPaid(paid);
        String unpaid = number(placed(checkout("149.00")));
        assertThat(stock(variant)).isEqualTo(3);

        assertThat(deleteAccount()).hasStatus(204);

        assertThat(status(unpaid)).isEqualTo("CANCELLED");
        assertThat(history(unpaid)).last().isEqualTo("PENDING_PAYMENT>CANCELLED ACCOUNT_DELETED customer");
        assertThat(stock(variant)).isEqualTo(4);
        assertThat(status(paid)).isEqualTo("PAID");
        assertThat(jdbc.sql("SELECT shipping_address ->> 'fullName' FROM shop.orders WHERE order_number = :number")
                        .param("number", paid)
                        .query(String.class)
                        .single())
                .isEqualTo("Ada Arı");
    }

    @Test
    void isRefusedWhileAnOrderIsBeingPaid() {
        String number = number(placed(checkout("149.00")));
        startCapture(number);

        assertProblem(deleteAccount(), 409, "PAYMENT_IN_PROGRESS");

        // Nothing happened: not to the order, the cart or the account.
        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(4);
        assertThat(cartQuantity(buyer, variant)).isEqualTo(1);
        assertThat(jdbc.sql("SELECT status FROM shop.users WHERE id = :id")
                        .param("id", buyer.id())
                        .query(String.class)
                        .single())
                .isEqualTo("ACTIVE");
    }

    private MvcTestResult deleteAccount() {
        return mvc.post()
                .uri("/api/v1/me/deletion")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(buyer.id()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + PASSWORD + "\"}")
                .exchange();
    }
}
