package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.StatementCounter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;

/**
 * The admin's list of orders (spec F5 §5.1). Acceptance criterion 5. The database holds the orders of other tests too,
 * so every query here names the customer.
 */
@Import(StatementCounter.Config.class)
class AdminOrderListTest extends AdminOrderApiTest {

    private JsonNode list(String query) {
        return ok(adminGet("?userId=" + buyer.id() + query));
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** A paid order, a second newer than the one before. */
    private String next() {
        clock.advance(Duration.ofSeconds(1));
        return paidOrder();
    }

    private void sendTo(String number, String recipient) {
        jdbc.sql("""
                        UPDATE shop.orders SET shipping_address = jsonb_set(shipping_address, '{fullName}', to_jsonb(:name::text))
                        WHERE order_number = :number
                        """).param("name", recipient).param("number", number).update();
    }

    private void placedAt(String number, String instant) {
        jdbc.sql("""
                        UPDATE shop.orders SET placed_at = :at::timestamptz,
                               reserved_until = :at::timestamptz + interval '15 minutes'
                        WHERE order_number = :number
                        """).param("at", instant).param("number", number).update();
    }

    @Test
    void newestFirstInPages() {
        String first = next();
        String second = next();
        String third = next();

        JsonNode page = list("&size=2");

        assertThat(numbers(page)).containsExactly(third, second);
        assertThat(page.path("page").path("totalElements").asInt()).isEqualTo(3);
        assertThat(numbers(list("&size=2&page=1"))).containsExactly(first);
        assertThat(list("").path("page").path("size").asInt()).isEqualTo(20);
        JsonNode order = page.path("content").get(0);
        assertThat(order.path("status").asString()).isEqualTo("PAID");
        assertThat(order.path("recipientName").asString()).isEqualTo("Ada Arı");
        assertThat(order.path("itemCount").asInt()).isEqualTo(2);
        assertThat(order.path("grandTotal").asString()).isEqualTo("249.00");
        assertThat(order.path("placedAt").asString()).isNotEmpty();
    }

    @Test
    void ordersClosedUnpaidComeOnlyIfAskedFor() {
        String paid = next();
        String refunded = next();
        jdbc.sql("UPDATE shop.orders SET status = 'CANCELLED', cancelled_at = now(), refunded_at = now()"
                        + " WHERE order_number = :number")
                .param("number", refunded)
                .update();
        String cancelled = unpaid();
        ok(cancel(cancelled));
        String expired = unpaid();
        jdbc.sql("UPDATE shop.orders SET status = 'EXPIRED' WHERE order_number = :number")
                .param("number", expired)
                .update();
        String pending = unpaid();

        assertThat(numbers(list(""))).containsExactly(pending, refunded, paid);
        assertThat(numbers(list("&status="))).containsExactly(pending, refunded, paid);
        assertThat(numbers(list("&status=EXPIRED"))).containsExactly(expired);
        assertThat(numbers(list("&status=CANCELLED"))).containsExactly(cancelled, refunded);
        assertThat(numbers(list("&status=PAID&status=EXPIRED"))).containsExactly(expired, paid);
        assertThat(numbers(list("&status=PAID,PENDING_PAYMENT"))).containsExactly(pending, paid);
    }

    @Test
    void openRefunds() {
        String done = next();
        String open = next();
        jdbc.sql("UPDATE shop.orders SET refund_started_at = now() WHERE order_number = :number")
                .param("number", open)
                .update();

        assertThat(numbers(list("&refundOpen=true"))).containsExactly(open);
        assertThat(numbers(list("&refundOpen=true&status=PREPARING"))).isEmpty();
        JsonNode all = list("&refundOpen=false").path("content");
        assertThat(all.findValuesAsString("number")).containsExactly(open, done);
        assertThat(all.findValuesAsString("refundOpen")).containsExactly("true", "false");
    }

    private String unpaid() {
        clock.advance(Duration.ofSeconds(1));
        inCart(buyer, variant("100.00", 5), 1);
        String number = number(placed(checkout("149.00")));
        emptyCart();
        return number;
    }

    /** Istanbul is three hours ahead of UTC. */
    @Test
    void daysAreThoseOfIstanbul() {
        String before = next();
        placedAt(before, "2026-03-09T20:59:59.999999Z");
        String first = next();
        placedAt(first, "2026-03-09T21:00:00Z");
        String last = next();
        placedAt(last, "2026-03-10T20:59:59.999999Z");
        String after = next();
        placedAt(after, "2026-03-10T21:00:00Z");

        assertThat(numbers(list("&from=2026-03-10&to=2026-03-10"))).containsExactly(last, first);
        assertThat(numbers(list("&from=2026-03-10"))).containsExactly(after, last, first);
        assertThat(numbers(list("&to=2026-03-10"))).containsExactly(last, first, before);
        assertThat(numbers(list("&from=2026-03-11&to=2026-03-10"))).isEmpty();
        assertThat(numbers(list("&from=-999999999-01-01&to=%2B999999999-12-31")))
                .hasSize(4);
        assertThat(numbers(list("&from=%2B999999999-12-31"))).isEmpty();
    }

    @Test
    void searchesNumbersAndRecipients() {
        String ada = next();
        String isik = next();
        sendTo(isik, "IŞIK ÇİÇEKÇİ");

        assertThat(numbers(list("&q=" + ada.toLowerCase()))).containsExactly(ada);
        assertThat(numbers(list("&q=" + ada.substring(8)))).containsExactly(ada);
        assertThat(numbers(list("&q=" + encoded("  ada arı ")))).containsExactly(ada);
        for (String q : List.of("ışık", "Işık", "IŞIK", "çiçek", "ÇİÇEK", "cicek", "ık çi")) {
            assertThat(numbers(list("&q=" + encoded(q)))).as(q).containsExactly(isik);
        }
        assertThat(numbers(list("&q=" + encoded("order-")))).as("e-mail").isEmpty();
        assertThat(numbers(list("&q="))).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"%%", "__", "!!", "A_a", "KV%"})
    void wildcardsAreOrdinaryCharacters(String q) {
        next();

        assertThat(numbers(list("&q=" + encoded(q)))).isEmpty();
    }

    @Test
    void wildcardsCanBeFound() {
        String number = next();
        sendTo(number, "100% Bal_!");

        assertThat(numbers(list("&q=" + encoded("0% b")))).containsExactly(number);
        assertThat(numbers(list("&q=" + encoded("l_!")))).containsExactly(number);
    }

    @Test
    void filtersWorkTogether() {
        String match = next();
        String otherStatus = next();
        ok(step(otherStatus, "preparation"));
        String otherName = next();
        sendTo(otherName, "Bora");
        String otherDay = next();
        placedAt(otherDay, "2026-03-10T12:00:00Z");
        Buyer otherCustomer = buyer;
        buyer = buyer();
        next();
        buyer = otherCustomer;

        assertThat(numbers(list("&status=PAID&from=2026-03-11&q=ada"))).containsExactly(match);
    }

    @Test
    void refusesWhatItCannotUnderstand() {
        assertFieldErrors(
                adminGet("?size=101&page=-1&q=a"), tuple("size", "Max"), tuple("page", "Min"), tuple("q", "Size"));
        assertFieldErrors(adminGet("?q=" + "a".repeat(101)), tuple("q", "Size"));
        assertFieldErrors(adminGet("?q=a%00b"), tuple("q", "Pattern"));
        for (String query : List.of("status=LOST", "from=10.03.2026", "to=2026-02-30", "userId=1", "page=x")) {
            assertProblem(adminGet("?" + query), 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void costsTheSameForAnyNumberOfOrders() {
        next();
        long one = StatementCounter.count(() -> list(""));
        next();
        next();

        assertThat(StatementCounter.count(() -> list(""))).isEqualTo(one).isEqualTo(2);
    }
}
