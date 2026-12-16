package com.kovan.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** {@link CartApi}, what the cart offers to ordering (spec F4 §5.1, §5.2, §8). */
@Import(TestReservations.Config.class)
class CartModuleApiTest extends CartApiTest {

    @Autowired
    private CartApi carts;

    @Autowired
    private TestReservations reservations;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    @AfterEach
    void cleanUp() {
        pool.shutdownNow();
        reservations.reset();
    }

    // --- purchasable lines ---

    /** Criterion 7: what is sold out or not on sale is not ordered. */
    @Test
    void purchasableLinesAreThoseThatCanBeBoughtInCartOrder() {
        UUID honey = variant("349.90", 10);
        UUID soldOut = variant("10.00", 5);
        UUID retired = variant("10.00", 5);
        UUID pollen = variant("20.00", 10);
        for (UUID variantId : List.of(honey, soldOut, retired, pollen)) {
            ok(add(variantId, 2));
        }
        setStock(soldOut, 0);
        setVariantActive(retired, false);

        List<PurchasableLine> lines = purchasableLines();

        assertThat(lines)
                .extracting(line -> line.variant().variantId(), PurchasableLine::quantity, PurchasableLine::lineTotal)
                .containsExactly(tuple(honey, 2, new BigDecimal("699.80")), tuple(pollen, 2, new BigDecimal("40.00")));
    }

    /** The customer must still hear of the correction: the next cart request reports and stores it. */
    @Test
    void purchasableLinesAreCorrectedButNothingIsStored() {
        UUID honey = variant("10.00", 5);
        UUID retired = variant("10.00", 5);
        ok(add(honey, 4));
        ok(add(retired, 1));
        setStock(honey, 3);
        setVariantActive(retired, false);

        assertThat(purchasableLines()).extracting(PurchasableLine::quantity).containsExactly(3);

        JsonNode cart = ok(getCart());
        assertThat(lines(cart)).containsExactly(line(honey, 3));
        assertThat(notices(cart)).containsExactly("QUANTITY_REDUCED " + honey + " 3", "UNAVAILABLE " + retired);
    }

    /** Criterion 9: the last piece is in the customer's own pending order, which the new one will replace. */
    @Test
    void piecesOfTheCustomersPendingOrderCanBeOrderedAgain() {
        UUID honey = variant("10.00", 1);
        ok(add(honey, 1));
        setStock(honey, 0);
        assertThat(purchasableLines()).isEmpty();

        reservations.reserve(userId, Map.of(honey, 1));

        assertThat(purchasableLines()).extracting(PurchasableLine::quantity).containsExactly(1);
    }

    // --- removing what was ordered ---

    @Test
    void removeOrderedKeepsWhatWasAddedSince() {
        UUID honey = variant("10.00", 10);
        UUID pollen = variant("10.00", 10);
        UUID propolis = variant("10.00", 10);
        UUID addedLater = variant("10.00", 10);
        ok(add(honey, 5));
        ok(add(pollen, 2));
        ok(add(propolis, 1));
        ok(add(addedLater, 1));

        removeOrdered(Map.of(honey, 3, pollen, 2, propolis, 4));

        assertThat(lines(ok(getCart()))).containsExactly(line(honey, 2), line(addedLater, 1));
    }

    @Test
    void removeOrderedIsFineWithoutTheLineOrTheCart() {
        UUID honey = variant("10.00", 10);
        removeOrdered(Map.of(honey, 1));
        assertThat(purchasableLines()).isEmpty();
        assertThat(count("carts", userId)).isZero();

        ok(add(honey, 2));
        removeOrdered(Map.of(variant("10.00", 10), 1));
        removeOrdered(Map.of());

        assertThat(lines(ok(getCart()))).containsExactly(line(honey, 2));
    }

    // --- locking (spec F4 §5.7) ---

    @Test
    void everyMethodHoldsTheCartUntilTheTransactionEnds() throws Exception {
        UUID honey = variant("10.00", 10);
        ok(add(honey, 1));

        assertCartWaits(() -> carts.lock(userId));
        assertCartWaits(() -> carts.purchasableLines(userId));
        assertCartWaits(() -> carts.removeOrdered(userId, Map.of()));
    }

    @Test
    void everyMethodNeedsTheTransactionOfTheCaller() {
        assertThatThrownBy(() -> carts.lock(userId)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> carts.purchasableLines(userId)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> carts.removeOrdered(userId, Map.of()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void assertCartWaits(Runnable call) throws Exception {
        Future<MvcTestResult> request = transaction.execute(status -> {
            call.run();
            Future<MvcTestResult> waiting = pool.submit(this::getCart);
            assertThatThrownBy(() -> waiting.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            return waiting;
        });
        assertThat(request.get(30, TimeUnit.SECONDS)).hasStatusOk();
    }

    private List<PurchasableLine> purchasableLines() {
        return transaction.execute(status -> carts.purchasableLines(userId));
    }

    private void removeOrdered(Map<UUID, Integer> quantities) {
        transaction.executeWithoutResult(status -> carts.removeOrdered(userId, quantities));
    }
}
