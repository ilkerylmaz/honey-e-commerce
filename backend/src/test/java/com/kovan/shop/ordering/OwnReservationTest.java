package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.ordering.application.ReservationExpiry;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Acceptance criterion 10: the cart does not count the customer's own unpaid order as sold (spec F4 §5.2). */
class OwnReservationTest extends OrderingApiTest {

    @Autowired
    private ReservationExpiry expiry;

    @Test
    void theCartStaysAsItIsWhileTheOrderIsUnpaid() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 3);
        Buyer other = buyer();
        inCart(other, variant, 3);
        String number = number(placed(checkout("349.00")));

        assertCart(buyer, 3, 0);
        assertCart(other, 2, 1);

        ok(cancel(number));
        assertCart(buyer, 3, 0);
    }

    @Test
    void theLastPieceIsNotShownAsSoldOut() {
        UUID variant = variant("100.00", 1);
        inCart(buyer, variant, 1);
        placed(checkout("149.00"));

        JsonNode cart = assertCart(buyer, 1, 0);
        assertThat(cart.path("lines").get(0).path("stockStatus").asString()).isEqualTo("LOW_STOCK");

        clock.advance(Duration.ofMinutes(16));
        expiry.run();
        assertThat(stock(variant)).isEqualTo(1);
        assertCart(buyer, 1, 0);
    }

    /** Paid pieces are gone: they no longer count for anyone. */
    @Test
    void aPaidOrderReservesNothing() {
        UUID variant = variant("100.00", 1);
        inCart(buyer, variant, 1);
        markPaid(number(placed(checkout("149.00"))));

        JsonNode cart = ok(call(HttpMethod.GET, "/api/v1/cart", buyer));

        assertThat(cart.path("lines").get(0).path("stockStatus").asString()).isEqualTo("OUT_OF_STOCK");
    }

    private JsonNode assertCart(Buyer who, int quantity, int notices) {
        JsonNode cart = ok(call(HttpMethod.GET, "/api/v1/cart", who));
        assertThat(cart.path("lines").get(0).path("quantity").asInt()).isEqualTo(quantity);
        assertThat(cart.path("notices")).hasSize(notices);
        return cart;
    }
}
