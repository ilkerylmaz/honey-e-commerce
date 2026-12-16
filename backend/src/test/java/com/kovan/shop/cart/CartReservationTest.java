package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/**
 * The cart of a customer with a pending order (spec F4 §5.2, acceptance criterion 10). The order has taken its pieces
 * from the stock, so the stock set here is what is left for everybody else.
 */
@Import(TestReservations.Config.class)
class CartReservationTest extends CartApiTest {

    @Autowired
    private TestReservations reservations;

    @AfterEach
    void resetReservations() {
        reservations.reset();
    }

    /** Criterion 10: stock 5, 3 in the cart, the same 3 in the pending order. */
    @Test
    void ownReservationCountsAsStockForTheCustomerOnly() {
        UUID honey = variant("10.00", 5);
        ok(add(honey, 3));
        order(honey, 3, 2);

        JsonNode cart = ok(getCart());
        assertThat(lines(cart)).containsExactly(line(honey, 3));
        assertThat(notices(cart)).isEmpty();
        assertThat(amount(cart, "subtotal")).isEqualTo("30.00");

        userId = customer();
        JsonNode other = ok(add(honey, 3));
        assertThat(lines(other)).containsExactly(line(honey, 2));
        assertThat(notices(other)).containsExactly("QUANTITY_REDUCED " + honey + " 2");
    }

    @Test
    void theLastPiecesReservedByTheCustomerAreNotSoldOut() {
        UUID honey = variant("10.00", 3);
        ok(add(honey, 3));
        order(honey, 3, 0);

        JsonNode cart = ok(getCart());
        assertThat(lines(cart)).containsExactly(line(honey, 3));
        assertThat(notices(cart)).isEmpty();
        assertThat(cart.path("lines").get(0).path("stockStatus").asString()).isEqualTo("LOW_STOCK");
        assertThat(cart.path("summary").path("itemCount").asInt()).isEqualTo(3);

        JsonNode storefront = ok(preview(item(honey, 3)));
        assertThat(notices(storefront)).containsExactly("OUT_OF_STOCK " + honey);
    }

    /** The order is over without a payment: its pieces are back in the stock and count once. */
    @Test
    void theCartStaysTheSameWhenTheReservationEnds() {
        UUID honey = variant("10.00", 3);
        ok(add(honey, 3));
        order(honey, 3, 0);
        ok(getCart());

        reservations.release(userId);
        setStock(honey, 3);

        JsonNode cart = ok(getCart());
        assertThat(lines(cart)).containsExactly(line(honey, 3));
        assertThat(notices(cart)).isEmpty();
    }

    /**
     * The order expires while the cart is being calculated. Read the other way round, the stock from before and the
     * reservation from after would add up to nothing, and the cart would be cut for good.
     */
    @Test
    void anOrderThatExpiresDuringTheRequestLosesNothing() {
        UUID honey = variant("10.00", 10);
        ok(add(honey, 8));
        order(honey, 8, 2);
        reservations.beforeRead(() -> {
            reservations.release(userId);
            setStock(honey, 10);
        });

        JsonNode cart = ok(getCart());

        assertThat(lines(cart)).containsExactly(line(honey, 8));
        assertThat(notices(cart)).isEmpty();
    }

    @Test
    void everyChangeOfTheCartCountsTheReservation() {
        UUID honey = variant("10.00", 5);
        UUID pollen = variant("10.00", 4);
        ok(add(honey, 3));
        reservations.reserve(userId, Map.of(honey, 3, pollen, 4));
        setStock(honey, 2);
        setStock(pollen, 0);

        assertThat(lines(ok(add(pollen, 1)))).containsExactly(line(honey, 3), line(pollen, 1));

        JsonNode raised = ok(update(honey, 7));
        assertThat(lines(raised)).containsExactly(line(honey, 5), line(pollen, 1));
        assertThat(notices(raised)).containsExactly("QUANTITY_REDUCED " + honey + " 5");

        JsonNode merged = ok(merge(UUID.randomUUID(), item(pollen, 9)));
        assertThat(lines(merged)).containsExactly(line(honey, 5), line(pollen, 4));
        assertThat(notices(merged)).containsExactly("QUANTITY_REDUCED " + pollen + " 4");

        assertThat(lines(ok(remove(honey)))).containsExactly(line(pollen, 4));
    }

    /** The preview is the guest's: it knows no customer, not even if a token is sent along. */
    @Test
    void previewUsesTheRealStock() {
        UUID honey = variant("10.00", 5);
        order(honey, 3, 2);

        JsonNode cart = ok(call(HttpMethod.POST, PREVIEW, userId, "{\"items\":[" + item(honey, 5) + "]}"));

        assertThat(lines(cart)).containsExactly(line(honey, 2));
    }

    /** A pending order of this customer: it holds {@code quantity}, {@code left} remain for others. */
    private void order(UUID variantId, int quantity, int left) {
        reservations.reserve(userId, Map.of(variantId, quantity));
        setStock(variantId, left);
    }
}
