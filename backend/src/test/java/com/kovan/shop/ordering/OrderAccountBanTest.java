package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.common.domain.Permissions;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** What becomes of the orders of a banned account (spec F5 §5.4). Acceptance criterion 19. */
class OrderAccountBanTest extends OrderingApiTest {

    private UUID admin;
    private UUID variant;

    @BeforeEach
    void fillCart() {
        admin = newAdmin();
        variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
    }

    @Test
    void cancelsTheUnpaidOrderAndKeepsThePaidOne() {
        String paid = number(placed(checkout("149.00")));
        markPaid(paid);
        String unpaid = number(placed(checkout("149.00")));
        assertThat(stock(variant)).isEqualTo(3);

        assertThat(ban(buyer)).hasStatus(204);

        assertThat(status(unpaid)).isEqualTo("CANCELLED");
        assertThat(history(unpaid)).last().isEqualTo("PENDING_PAYMENT>CANCELLED ACCOUNT_BANNED other");
        assertThat(stock(variant)).isEqualTo(4);
        assertThat(status(paid)).isEqualTo("PAID");
        ok(asAdmin(admin, HttpMethod.POST, "/" + paid + "/preparation", null));
        // The customer's access token is still valid, but buys nothing any more.
        assertProblem(checkout("149.00"), 403, "AUTH_ACCOUNT_DISABLED");
    }

    /** Unlike a deletion, the ban does not wait for the bank. */
    @Test
    void leavesAnOrderThatIsBeingPaid() {
        String number = number(placed(checkout("149.00")));
        startCapture(number);

        assertThat(ban(buyer)).hasStatus(204);

        assertThat(accountStatus(buyer)).isEqualTo("BANNED");
        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(4);
    }

    /** Whoever comes first: no unpaid order of a banned account is left, and its stock is back. */
    @Test
    void aCheckoutAtTheSameMomentLeavesNoOrder() throws Exception {
        for (int round = 0; round < 10; round++) {
            Buyer who = buyer();
            UUID piece = variant("100.00", 1);
            inCart(who, piece, 1);
            CountDownLatch start = new CountDownLatch(1);
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<MvcTestResult> checkout = pool.submit(() -> {
                    start.await();
                    return checkout(who, UUID.randomUUID(), "149.00");
                });
                Future<MvcTestResult> ban = pool.submit(() -> {
                    start.await();
                    return ban(who);
                });
                start.countDown();

                assertThat(checkout.get(30, TimeUnit.SECONDS).getResponse().getStatus())
                        .isIn(201, 403);
                assertThat(ban.get(30, TimeUnit.SECONDS)).hasStatus(204);
            }
            assertThat(accountStatus(who)).isEqualTo("BANNED");
            assertThat(stock(piece)).isEqualTo(1);
            assertThat(jdbc.sql("SELECT count(*) FROM shop.orders WHERE user_id = :id AND status <> 'CANCELLED'")
                            .param("id", who.id())
                            .query(Integer.class)
                            .single())
                    .isZero();
        }
    }

    private String accountStatus(Buyer who) {
        return jdbc.sql("SELECT status FROM shop.users WHERE id = :id")
                .param("id", who.id())
                .query(String.class)
                .single();
    }

    private MvcTestResult ban(Buyer who) {
        return mvc.post()
                .uri("/api/v1/admin/users/" + who.id() + "/ban")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(admin, Permissions.USER_MANAGE))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Sahte siparişler\"}")
                .exchange();
    }
}
