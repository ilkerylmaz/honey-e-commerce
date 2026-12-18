package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.StatementCounter;
import com.kovan.shop.common.domain.Permissions;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** An admin sees an order and moves it on (spec F5 §5.1, §5.2). Acceptance criteria 1, 2, 4, 22 and 28. */
@Import(StatementCounter.Config.class)
@ExtendWith(OutputCaptureExtension.class)
class AdminOrderTest extends AdminOrderApiTest {

    // --- the way of an order ---

    /** Criterion 1; the mails are in OrderStatusMailTest. */
    @Test
    void aPaidOrderIsPreparedShippedAndDelivered() {
        String number = paidOrder();

        assertThat(ok(step(number, "preparation")).path("status").asString()).isEqualTo("PREPARING");
        clock.advance(Duration.ofSeconds(1));
        JsonNode shipped = ok(ship(number, shipment("  Arı Kargo ", "TR 123")));
        assertThat(shipped.path("status").asString()).isEqualTo("SHIPPED");
        assertThat(shipped.path("shipment").path("carrier").asString()).isEqualTo("Arı Kargo");
        clock.advance(Duration.ofSeconds(1));
        JsonNode delivered = ok(step(number, "delivery"));

        assertThat(delivered.path("status").asString()).isEqualTo("DELIVERED");
        assertThat(delivered.path("history").valueStream())
                .extracting(
                        change -> change.path("fromStatus").asString(null),
                        change -> change.path("toStatus").asString(),
                        change -> change.path("changedBy").asString())
                .containsExactly(
                        tuple(null, "PENDING_PAYMENT", "CUSTOMER"),
                        tuple("PAID", "PREPARING", "ADMIN"),
                        tuple("PREPARING", "SHIPPED", "ADMIN"),
                        tuple("SHIPPED", "DELIVERED", "ADMIN"));
        JsonNode stored = ok(adminGet("/" + number));
        assertThat(stored.path("status").asString()).isEqualTo("DELIVERED");
        assertThat(stored.path("history")).hasSize(4);
        assertThat(stored.path("shipment")).isEqualTo(delivered.path("shipment"));
        assertThat(logs(number))
                .containsExactly(
                        "ORDER_PREPARING {\"status\": \"PAID\"} {\"status\": \"PREPARING\"}",
                        "ORDER_SHIPPED {\"status\": \"PREPARING\"} {\"status\": \"SHIPPED\", \"carrier\": \"Arı Kargo\","
                                + " \"trackingNumber\": \"TR 123\"}",
                        "ORDER_DELIVERED {\"status\": \"SHIPPED\"} {\"status\": \"DELIVERED\"}");

        JsonNode seen = ok(getOrder(number));
        assertThat(seen.path("status").asString()).isEqualTo("DELIVERED");
        assertThat(seen.path("shipment").path("trackingNumber").asString()).isEqualTo("TR 123");
        assertThat(seen.path("shipment").path("shippedAt").asString()).isNotEmpty();
        assertThat(seen.path("deliveredAt").asString()).isNotEmpty();
        // Nothing about the admin, nor what only an admin sees.
        assertThat(seen.toString()).doesNotContain(admin.toString(), "history", "sku");
    }

    /** Criterion 4. */
    @Test
    void carrierAndTrackingNumberAreOptionalAndCanBeCorrected() {
        String number = shippedOrder(NO_SHIPMENT);
        JsonNode shipment = ok(getOrder(number)).path("shipment");
        assertThat(shipment.path("shippedAt").asString()).isNotEmpty();
        assertThat(shipment.hasNonNull("carrier")).isFalse();
        assertThat(shipment.hasNonNull("trackingNumber")).isFalse();

        assertThat(ok(correct(number, shipment("Arı", "1")))
                        .path("shipment")
                        .path("carrier")
                        .asString())
                .isEqualTo("Arı");
        // Saved again as it is: nothing to log.
        ok(correct(number, shipment("Arı", "1")));
        JsonNode cleared = ok(correct(number, shipment(" ", "2"))).path("shipment");
        assertThat(cleared.hasNonNull("carrier")).isFalse();
        assertThat(cleared.path("trackingNumber").asString()).isEqualTo("2");
        assertThat(cleared.path("shippedAt")).isEqualTo(shipment.path("shippedAt"));

        assertThat(logs(number).stream().skip(2))
                .containsExactly(
                        "ORDER_SHIPMENT_CORRECTED {} {\"carrier\": \"Arı\", \"trackingNumber\": \"1\"}",
                        "ORDER_SHIPMENT_CORRECTED {\"carrier\": \"Arı\", \"trackingNumber\": \"1\"}"
                                + " {\"trackingNumber\": \"2\"}");
        assertThat(history(number)).hasSize(3);
    }

    @Test
    void shipmentTextsAreOneShortLine() {
        String number = paidOrder();
        ok(step(number, "preparation"));

        assertFieldErrors(
                ship(number, shipment("a".repeat(61), "1\\n2")),
                tuple("carrier", "Size"),
                tuple("trackingNumber", "SHIPMENT_INVALID_CHARACTERS"));
        assertFieldErrors(
                ship(number, shipment("\\u0000", "\\u202E12")),
                tuple("carrier", "SHIPMENT_INVALID_CHARACTERS"),
                tuple("trackingNumber", "SHIPMENT_INVALID_CHARACTERS"));
        assertThat(ship(number, null)).hasStatus4xxClientError();
        assertThat(status(number)).isEqualTo("PREPARING");

        ok(ship(number, shipment("ı".repeat(60), "1".repeat(60))));
        assertFieldErrors(correct(number, shipment("a".repeat(61), "1")), tuple("carrier", "Size"));
    }

    /** Criterion 2. */
    @Test
    void noStepIsSkippedOrRepeated() {
        String number = paidOrder();
        assertProblem(ship(number, NO_SHIPMENT), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(correct(number, NO_SHIPMENT), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(step(number, "delivery"), 409, "ORDER_INVALID_TRANSITION");
        assertUntouched(number, "PAID");

        ok(step(number, "preparation"));
        assertProblem(step(number, "preparation"), 409, "ORDER_INVALID_TRANSITION");
        ok(ship(number, NO_SHIPMENT));
        assertProblem(ship(number, shipment("Arı", "1")), 409, "ORDER_INVALID_TRANSITION");
        ok(step(number, "delivery"));
        assertProblem(step(number, "delivery"), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(correct(number, shipment("Arı", "1")), 409, "ORDER_INVALID_TRANSITION");

        assertThat(status(number)).isEqualTo("DELIVERED");
        assertThat(history(number)).hasSize(4);
        assertThat(logs(number)).hasSize(3);
        assertThat(ok(adminGet("/" + number)).path("shipment").hasNonNull("carrier"))
                .isFalse();
    }

    /** Criterion 2. */
    @Test
    void anUnpaidOrderIsNoneOfTheAdminsBusiness() {
        inCart(buyer, variant("100.00", 5), 1);
        String number = number(placed(checkout("149.00")));

        assertProblem(step(number, "preparation"), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(ship(number, NO_SHIPMENT), 409, "ORDER_INVALID_TRANSITION");
        assertProblem(step(number, "delivery"), 409, "ORDER_INVALID_TRANSITION");

        assertUntouched(number, "PENDING_PAYMENT");
    }

    // --- the order ---

    @Test
    void showsWhatTheCustomerSeesAndMore() {
        String number = paidOrder();

        JsonNode order = ok(adminGet("/" + number));

        JsonNode seen = ok(getOrder(number));
        for (String field : List.of("number", "status", "placedAt", "paidAt", "grandTotal", "shippingAddress")) {
            assertThat(order.path(field)).as(field).isEqualTo(seen.path(field));
        }
        assertThat(order.path("payment")).isEqualTo(seen.path("payment"));
        assertThat(order.path("id").asString())
                .isEqualTo(jdbc.sql("SELECT id::text FROM shop.orders WHERE order_number = :number")
                        .param("number", number)
                        .query(String.class)
                        .single());
        assertThat(seen.has("id")).as("the customer knows the number only").isFalse();
        JsonNode item = order.path("items").get(0);
        assertThat(item.path("sku").asString()).isNotEmpty();
        assertThat(item.path("productName").asString()).isEqualTo("Kestane Balı");
        assertThat(item.path("coverImage").path("url").asString()).isNotEmpty();
        JsonNode customer = order.path("customer");
        assertThat(customer.path("id").asString()).isEqualTo(buyer.id().toString());
        assertThat(customer.path("firstName").asString()).isEqualTo("Ada");
        assertThat(customer.path("email").asString()).startsWith("order-");
        assertThat(order.path("legalAcceptances").valueStream())
                .extracting(acceptance -> acceptance.path("document").asString())
                .containsExactlyInAnyOrder("PRE_INFO_FORM", "DISTANCE_SALES");
        assertThat(order.path("legalAcceptances").get(0).path("version").asString())
                .isNotEmpty();

        assertProblem(adminGet("/KV-2026-999999999"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(step("KV-2026-999999999", "preparation"), 404, "RESOURCE_NOT_FOUND");
    }

    /** Who closed an order and why. */
    @Test
    void showsWhyAnOrderWasClosed() {
        inCart(buyer, variant("100.00", 5), 1);
        String number = number(placed(checkout("149.00")));
        ok(cancel(number));

        JsonNode last = ok(adminGet("/" + number)).path("history").get(1);

        assertThat(last.path("toStatus").asString()).isEqualTo("CANCELLED");
        assertThat(last.path("changedBy").asString()).isEqualTo("CUSTOMER");
        assertThat(last.path("reason").asString()).isEqualTo("CUSTOMER");
    }

    @Test
    void theOrderOfADeletedAccountStillArrives() {
        String number = paidOrder();
        jdbc.sql("""
                        UPDATE shop.users SET status = 'DELETED', deleted_at = now(), email = 'deleted:' || id,
                               first_name = NULL, last_name = NULL, phone = NULL
                        WHERE id = :id
                        """).param("id", buyer.id()).update();

        ok(step(number, "preparation"));
        ok(ship(number, NO_SHIPMENT));
        JsonNode order = ok(step(number, "delivery"));

        assertThat(order.hasNonNull("customer")).isFalse();
        assertThat(order.path("shippingAddress").path("fullName").asString()).isEqualTo("Ada Arı");
    }

    @Test
    void costsTheSameForAnyNumberOfLines() {
        String small = paidOrder();
        for (int i = 0; i < 5; i++) {
            inCart(buyer, variant("1.00", 5), 1);
        }
        String large = number(placed(checkout("54.00")));

        // order, lines, pictures, customer, history, legal texts
        assertThat(StatementCounter.count(() -> ok(adminGet("/" + small)))).isEqualTo(6);
        assertThat(StatementCounter.count(() -> ok(adminGet("/" + large)))).isEqualTo(6);
    }

    // --- who may ---

    /** Criterion 28. */
    @ParameterizedTest
    @CsvSource({
        "GET,''",
        "GET,/{n}",
        "POST,/{n}/preparation",
        "POST,/{n}/shipment",
        "PUT,/{n}/shipment",
        "POST,/{n}/delivery"
    })
    void onlyOrderManagersGetIn(String method, String path) {
        String number = paidOrder();
        String uri = ADMIN_ORDERS + path.replace("{n}", number);

        assertProblem(request(method, uri, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(request(method, uri, token(buyer.id())), 403, "AUTH_ACCESS_DENIED");
        assertProblem(request(method, uri, token(admin, Permissions.CATALOG_WRITE)), 403, "AUTH_ACCESS_DENIED");

        assertUntouched(number, "PAID");
    }

    private MvcTestResult request(String method, String uri, String token) {
        var request = mvc.method(HttpMethod.valueOf(method))
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(NO_SHIPMENT);
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request.exchange();
    }

    /** Criterion 22: the access token still has the permission, the account has not. */
    @Test
    void anOldTokenChangesNothing() {
        String paid = paidOrder();
        String shipped = shippedOrder(NO_SHIPMENT);
        int logged = logs(shipped).size();
        UUID banned = newAdmin();
        UUID demoted = newAdmin();
        UUID deleted = newAdmin();
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", banned)
                .update();
        jdbc.sql("DELETE FROM shop.user_roles WHERE user_id = :id")
                .param("id", demoted)
                .update();
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", deleted)
                .update();

        assertRefusedEverywhere(banned, paid, shipped, 403, "AUTH_ACCOUNT_DISABLED");
        assertRefusedEverywhere(demoted, paid, shipped, 403, "AUTH_ACCESS_DENIED");
        assertRefusedEverywhere(deleted, paid, shipped, 401, "AUTH_UNAUTHENTICATED");

        assertUntouched(paid, "PAID");
        assertThat(status(shipped)).isEqualTo("SHIPPED");
        assertThat(logs(shipped)).hasSize(logged);
    }

    private void assertRefusedEverywhere(UUID who, String paid, String shipped, int status, String code) {
        assertProblem(asAdmin(who, HttpMethod.POST, "/" + paid + "/preparation", null), status, code);
        assertProblem(asAdmin(who, HttpMethod.POST, "/" + paid + "/shipment", NO_SHIPMENT), status, code);
        assertProblem(asAdmin(who, HttpMethod.PUT, "/" + shipped + "/shipment", NO_SHIPMENT), status, code);
        assertProblem(asAdmin(who, HttpMethod.POST, "/" + shipped + "/delivery", null), status, code);
    }

    /** Criterion 26, and spec §8.2 for the application's log. */
    @Test
    void neitherLogNamesTheCustomer(CapturedOutput output) {
        String number = paidOrder();
        String email = ok(adminGet("/" + number)).path("customer").path("email").asString();
        ok(adminGet("?q=Ada%20Ar%C4%B1"));
        ok(step(number, "preparation"));
        ok(ship(number, shipment("Arı Kargo", "1")));

        assertThat(output.getAll())
                .contains("ORDER_SHIPPED of order " + number)
                .doesNotContain(email, "Ada Arı", "Çiçek Sokak");
        assertThat(String.join("\n", logs(number))).doesNotContain(email, "Ada", "Çiçek", "+90555");
    }
}
