package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.StatementCounter;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Reading and cancelling orders (spec F4 §5). */
@Import(StatementCounter.Config.class)
class OrdersTest extends OrderingApiTest {

    /** Acceptance criterion 17. */
    @Test
    void ordersBelongToTheirCustomer() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String path = ORDERS + "/" + number(placed(checkout("149.00")));
        Buyer other = buyer();

        assertProblem(call(HttpMethod.GET, path, other), 404, "RESOURCE_NOT_FOUND");
        assertProblem(call(HttpMethod.POST, path + "/cancel", other), 404, "RESOURCE_NOT_FOUND");
        assertThat(ok(call(HttpMethod.GET, ORDERS, other)).path("content")).isEmpty();
        assertProblem(getOrder("KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(cancel("KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");

        assertProblem(call(HttpMethod.GET, path, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.POST, path + "/cancel", null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.GET, ORDERS, null), 401, "AUTH_UNAUTHENTICATED");
        assertThat(stock(variant)).isEqualTo(4);
    }

    @Test
    void listsNewestFirstWithoutThoseClosedUnpaid() {
        UUID variant = variant("100.00", 50);
        inCart(buyer, variant, 2);
        String paid = number(placed(checkout("249.00")));
        markPaid(paid);
        clock.advance(Duration.ofSeconds(1));
        String refunded = number(placed(checkout("249.00")));
        markPaid(refunded);
        jdbc.sql(
                        "UPDATE shop.orders SET status = 'CANCELLED', cancelled_at = now(), refunded_at = now() WHERE order_number = :number")
                .param("number", refunded)
                .update();
        clock.advance(Duration.ofSeconds(1));
        String cancelled = number(placed(checkout("249.00")));
        ok(cancel(cancelled));
        clock.advance(Duration.ofSeconds(1));
        String expired = number(placed(checkout("249.00")));
        jdbc.sql("UPDATE shop.orders SET status = 'EXPIRED' WHERE order_number = :number")
                .param("number", expired)
                .update();
        clock.advance(Duration.ofSeconds(1));
        String pending = number(placed(checkout("249.00")));

        JsonNode page = ok(call(HttpMethod.GET, ORDERS, buyer));

        assertThat(numbers(page)).containsExactly(pending, refunded, paid);
        assertThat(page.path("page").path("totalElements").asInt()).isEqualTo(3);
        assertThat(page.path("page").path("size").asInt()).isEqualTo(10);
        JsonNode first = page.path("content").get(0);
        assertThat(first.path("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(first.path("grandTotal").asString()).isEqualTo("249.00");
        assertThat(first.path("itemCount").asInt()).isEqualTo(2);
        assertThat(first.path("placedAt").asString()).isNotEmpty();
        // Their own address still shows them.
        assertThat(ok(getOrder(expired)).path("payment").path("state").asString())
                .isEqualTo("CLOSED");
        assertThat(ok(getOrder(cancelled)).path("status").asString()).isEqualTo("CANCELLED");
        assertThat(ok(getOrder(refunded)).path("payment").path("state").asString())
                .isEqualTo("PAID");
    }

    @Test
    void pagesThroughTheList() {
        UUID variant = variant("100.00", 50);
        inCart(buyer, variant, 1);
        String older = number(placed(checkout("149.00")));
        markPaid(older);
        clock.advance(Duration.ofSeconds(1));
        String newer = number(placed(checkout("149.00")));

        assertThat(numbers(ok(call(HttpMethod.GET, ORDERS + "?size=1", buyer)))).containsExactly(newer);
        JsonNode second = ok(call(HttpMethod.GET, ORDERS + "?page=1&size=1", buyer));
        assertThat(numbers(second)).containsExactly(older);
        assertThat(second.path("page").path("totalPages").asInt()).isEqualTo(2);

        assertFieldErrors(call(HttpMethod.GET, ORDERS + "?size=51", buyer), tuple("size", "Max"));
        assertFieldErrors(
                call(HttpMethod.GET, ORDERS + "?size=0&page=-1", buyer), tuple("size", "Min"), tuple("page", "Min"));
    }

    @Test
    void showsHowItWasPaid() {
        inCart(buyer, variant("100.00", 5), 1);
        String number = number(placed(checkout("149.00")));
        startCapture(number);
        assertThat(ok(getOrder(number)).path("payment").path("state").asString())
                .isEqualTo("PROCESSING");
        markPaid(number);

        JsonNode order = ok(getOrder(number));

        assertThat(order.path("status").asString()).isEqualTo("PAID");
        assertThat(order.path("paidAt").asString()).isNotEmpty();
        assertThat(order.path("payment").path("state").asString()).isEqualTo("PAID");
        assertThat(order.path("payment").path("cardLast4").asString()).isEqualTo("0008");
        assertThat(order.path("payment").path("cardAssociation").asString()).isEqualTo("MASTER_CARD");
    }

    /** Acceptance criterion 16. */
    @Test
    void cancellingGivesTheStockBackOnce() {
        UUID honey = variant("100.00", 5);
        UUID pollen = variant("50.00", 5);
        inCart(buyer, honey, 2);
        inCart(buyer, pollen, 1);
        String number = number(placed(checkout("299.00")));
        assertThat(stock(honey)).isEqualTo(3);

        assertThat(ok(cancel(number)).path("status").asString()).isEqualTo("CANCELLED");
        assertThat(ok(cancel(number)).path("status").asString()).isEqualTo("CANCELLED");

        assertThat(stock(honey)).isEqualTo(5);
        assertThat(stock(pollen)).isEqualTo(5);
        assertThat(history(number))
                .containsExactly("->PENDING_PAYMENT - customer", "PENDING_PAYMENT>CANCELLED CUSTOMER customer");
        assertThat(cartQuantity(buyer, honey)).isEqualTo(2);
        // Ready for another order.
        placed(checkout("299.00"));
    }

    /** Acceptance criteria 14 and 16. */
    @Test
    void onlyAnUnpaidOrderCanBeCancelled() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String number = number(placed(checkout("149.00")));
        startCapture(number);

        assertProblem(cancel(number), 409, "PAYMENT_IN_PROGRESS");
        markPaid(number);
        assertProblem(cancel(number), 409, "ORDER_INVALID_TRANSITION");

        assertThat(status(number)).isEqualTo("PAID");
        assertThat(stock(variant)).isEqualTo(4);
        assertThat(history(number)).hasSize(1);
    }

    @Test
    void costsTheSameForAnyNumberOfOrdersAndLines() {
        inCart(buyer, variant("1.00", 50), 1);
        String small = number(placed(checkout("50.00")));
        markPaid(small);
        assertThat(StatementCounter.count(() -> ok(getOrder(small)))).isEqualTo(3);
        long list = StatementCounter.count(() -> ok(call(HttpMethod.GET, ORDERS, buyer)));
        for (int i = 0; i < 5; i++) {
            inCart(buyer, variant("1.00", 50), 1);
        }
        String large = number(placed(checkout("55.00")));

        // order, lines, pictures
        assertThat(StatementCounter.count(() -> ok(getOrder(large)))).isEqualTo(3);
        assertThat(StatementCounter.count(() -> ok(call(HttpMethod.GET, ORDERS, buyer))))
                .isEqualTo(list)
                .isLessThanOrEqualTo(2);
    }

    private static List<String> numbers(JsonNode page) {
        return page.path("content")
                .valueStream()
                .map(order -> order.path("number").asString())
                .toList();
    }
}
