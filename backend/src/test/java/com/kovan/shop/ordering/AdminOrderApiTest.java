package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.common.domain.Permissions;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Works on the orders of {@link #buyer} as {@link #admin}, who really has the role. */
abstract class AdminOrderApiTest extends OrderingApiTest {

    static final String ADMIN_ORDERS = "/api/v1/admin/orders";

    static final String NO_SHIPMENT = "{}";

    UUID admin;

    @BeforeEach
    void insertAdmin() {
        admin = newAdmin();
    }

    UUID newAdmin() {
        UUID id = buyer().id();
        jdbc.sql("INSERT INTO shop.user_roles (user_id, role_id) SELECT :id, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("id", id)
                .update();
        return id;
    }

    String paidOrder() {
        inCart(buyer, variant("100.00", 5), 2);
        String number = number(placed(checkout("249.00")));
        markPaid(number);
        emptyCart();
        return number;
    }

    void emptyCart() {
        jdbc.sql("DELETE FROM shop.cart_items WHERE cart_id = (SELECT id FROM shop.carts WHERE user_id = :id)")
                .param("id", buyer.id())
                .update();
    }

    String shippedOrder(String shipment) {
        String number = paidOrder();
        ok(step(number, "preparation"));
        ok(ship(number, shipment));
        return number;
    }

    static String shipment(String carrier, String trackingNumber) {
        return """
                {"carrier":"%s","trackingNumber":"%s"}""".formatted(carrier, trackingNumber);
    }

    // --- requests ---

    /** @param path taken as written: query strings are already encoded */
    MvcTestResult asAdmin(UUID who, HttpMethod method, String path, String body) {
        var request = mvc.method(method)
                .uri(URI.create(ADMIN_ORDERS + path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(who, Permissions.ORDER_MANAGE));
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    MvcTestResult adminGet(String path) {
        return asAdmin(admin, HttpMethod.GET, path, null);
    }

    /** @param step preparation or delivery */
    MvcTestResult step(String number, String step) {
        return asAdmin(admin, HttpMethod.POST, "/" + number + "/" + step, null);
    }

    MvcTestResult ship(String number, String body) {
        return asAdmin(admin, HttpMethod.POST, "/" + number + "/shipment", body);
    }

    MvcTestResult correct(String number, String body) {
        return asAdmin(admin, HttpMethod.PUT, "/" + number + "/shipment", body);
    }

    static List<String> numbers(JsonNode page) {
        return page.path("content")
                .valueStream()
                .map(order -> order.path("number").asString())
                .toList();
    }

    /** "ACTION before after" of what was logged about the order, oldest first. */
    List<String> logs(String number) {
        return jdbc.sql("""
                        SELECT action || ' ' || before::text || ' ' || after::text FROM shop.audit_logs
                        WHERE entity_type = 'ORDER' AND entity_label = :number
                          AND entity_id = (SELECT id FROM shop.orders WHERE order_number = :number)
                        ORDER BY created_at
                        """).param("number", number).query(String.class).list();
    }

    void assertUntouched(String number, String status) {
        assertThat(status(number)).isEqualTo(status);
        assertThat(logs(number)).isEmpty();
    }
}
