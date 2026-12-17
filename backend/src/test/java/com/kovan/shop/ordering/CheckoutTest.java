package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** POST /checkout (spec F4 §5.1, §5.2). */
class CheckoutTest extends OrderingApiTest {

    @Test
    void placesAnOrderWithCopiesOfEverything() {
        ProductRow honey = product("120.50", 10);
        UUID honeyVariant = honey.variantIds().getFirst();
        UUID pollen = variant("80.00", 4);
        inCart(buyer, honeyVariant, 2);
        inCart(buyer, pollen, 1);
        UUID billing = address(buyer.id(), "Fatura Caddesi No 7");
        clock.freeze();
        Instant now = now();

        MvcTestResult result = checkoutWith(
                buyer, UUID.randomUUID().toString(), body(buyer.addressId(), billing, "  Zile basma  ", "370.00"));

        JsonNode order = placed(result);
        String number = number(order);
        assertThat(number).matches("KV-\\d{4}-\\d{6,}");
        assertThat(result).hasHeader(HttpHeaders.LOCATION, ORDERS + "/" + number);
        assertThat(order.path("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(Instant.parse(order.path("placedAt").asString())).isEqualTo(now);
        assertThat(Instant.parse(order.path("reservedUntil").asString())).isEqualTo(now.plus(Duration.ofMinutes(15)));
        assertThat(order.path("paidAt").isNull()).isTrue();
        assertThat(order.path("subtotal").asString()).isEqualTo("321.00");
        assertThat(order.path("shippingFee").asString()).isEqualTo("49.00");
        assertThat(order.path("grandTotal").asString()).isEqualTo("370.00");
        // 241.00 and 80.00 at 1 %: 2.39 + 0.79; 49.00 at 20 %: 8.17
        assertThat(order.path("taxTotal").asString()).isEqualTo("11.35");
        assertThat(order.path("customerNote").asString()).isEqualTo("Zile basma");
        JsonNode address = order.path("shippingAddress");
        assertThat(address.path("addressLine").asString()).isEqualTo("Çiçek Sokak No 1");
        assertThat(address.path("fullName").asString()).isEqualTo("Ada Arı");
        assertThat(address.path("phone").asString()).isEqualTo("+905551112233");
        assertThat(address.path("cityName").asString()).isNotEmpty();
        assertThat(address.path("districtName").asString()).isNotEmpty();
        assertThat(address.path("postalCode").asString()).isEqualTo("53200");
        assertThat(order.path("billingAddress").path("addressLine").asString()).isEqualTo("Fatura Caddesi No 7");
        assertThat(order.path("payment").path("state").asString()).isEqualTo("AWAITING");
        assertThat(order.path("payment").path("lastFailure").isNull()).isTrue();

        assertThat(order.path("items")).hasSize(2);
        JsonNode line = order.path("items").get(0);
        assertThat(line.path("productName").asString()).isEqualTo("Kestane Balı");
        assertThat(line.path("productSlug").asString()).isEqualTo(honey.slug());
        assertThat(line.path("coverImage").path("url").asString()).isNotEmpty();
        assertThat(line.path("weightGrams").asInt()).isEqualTo(250);
        assertThat(line.path("packaging").asString()).isEqualTo("GLASS");
        assertThat(line.path("originRegion").asString()).isEqualTo("Karadeniz");
        assertThat(line.path("unitPrice").asString()).isEqualTo("120.50");
        assertThat(line.path("quantity").asInt()).isEqualTo(2);
        assertThat(line.path("lineTotal").asString()).isEqualTo("241.00");

        assertThat(stock(honeyVariant)).isEqualTo(8);
        assertThat(stock(pollen)).isEqualTo(3);
        // The cart waits for the payment.
        assertThat(cartQuantity(buyer, honeyVariant)).isEqualTo(2);
        assertThat(history(number)).containsExactly("->PENDING_PAYMENT - customer");
        // What was answered is what was stored.
        assertThat(ok(getOrder(number))).isEqualTo(order);
    }

    @Test
    void billingAddressIsTheShippingAddressUnlessChosen() {
        inCart(buyer, variant("100.00", 1), 1);

        JsonNode order = placed(checkout("149.00"));

        assertThat(order.path("billingAddress")).isEqualTo(order.path("shippingAddress"));
        assertThat(order.path("customerNote").isNull()).isTrue();
    }

    /** Acceptance criterion 24. */
    @Test
    void storesWhichTextsWereAcceptedAndFromWhere() {
        inCart(buyer, variant("100.00", 1), 1);
        JsonNode order = placed(checkout("149.00"));

        List<Map<String, Object>> acceptances =
                jdbc.sql("""
                        SELECT a.document_type AS type, a.document_version AS version, host(a.ip) AS ip,
                               a.accepted_at = o.placed_at AS with_order
                        FROM shop.legal_acceptances a JOIN shop.orders o ON o.id = a.order_id
                        WHERE o.order_number = :number
                        """).param("number", number(order)).query().listOfRows();

        assertThat(acceptances)
                .containsExactlyInAnyOrder(
                        Map.of("type", "PRE_INFO_FORM", "version", "1.0", "ip", "127.0.0.1", "with_order", true),
                        Map.of("type", "DISTANCE_SALES", "version", "1.0", "ip", "127.0.0.1", "with_order", true));
    }

    /** Acceptance criterion 19. */
    @Test
    void shippingIsFreeFromTheThresholdOn() {
        inCart(buyer, variant("375.00", 5), 2);

        JsonNode order = placed(checkout("750.00"));

        assertThat(order.path("shippingFee").asString()).isEqualTo("0.00");
        assertThat(order.path("grandTotal").asString()).isEqualTo("750.00");
        assertThat(order.path("taxTotal").asString()).isEqualTo("7.43");
    }

    /** Acceptance criterion 18. */
    @Test
    void laterChangesDoNotReachTheOrder() {
        ProductRow product = product("100.00", 5);
        UUID variant = product.variantIds().getFirst();
        inCart(buyer, variant, 1);
        JsonNode before = placed(checkout("149.00"));

        setPrice(variant, "999.00");
        jdbc.sql("UPDATE shop.product_translations SET name = 'Başka', slug = slug || '-x' WHERE product_id = :id")
                .param("id", product.id())
                .update();
        jdbc.sql("UPDATE shop.addresses SET address_line = 'Taşındım No 99' WHERE id = :id")
                .param("id", buyer.addressId())
                .update();

        assertThat(ok(getOrder(number(before)))).isEqualTo(before);
    }

    /** Acceptance criterion 6. */
    @Test
    void refusesATotalTheCustomerHasNotSeen() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        setPrice(variant, "101.00");

        assertProblem(checkout("149.00"), 409, "CHECKOUT_TOTAL_CHANGED");

        assertThat(orderCount(buyer)).isZero();
        assertThat(stock(variant)).isEqualTo(5);
        placed(checkout("150.00"));
    }

    /** Acceptance criterion 7, the part before the payment. */
    @Test
    void leavesOutWhatIsSoldOut() {
        UUID available = variant("100.00", 5);
        UUID soldOut = variant("70.00", 0);
        inCart(buyer, soldOut, 1);
        inCart(buyer, available, 1);

        JsonNode order = placed(checkout("149.00"));

        assertThat(order.path("items")).hasSize(1);
        assertThat(stock(soldOut)).isZero();
        assertThat(cartQuantity(buyer, soldOut)).isEqualTo(1);
    }

    @Test
    void refusesACartWithNothingToBuy() {
        assertProblem(checkout("49.00"), 409, "CHECKOUT_CART_EMPTY");

        inCart(buyer, variant("70.00", 0), 1);
        assertProblem(checkout("49.00"), 409, "CHECKOUT_CART_EMPTY");
        assertThat(orderCount(buyer)).isZero();
    }

    /** Acceptance criterion 8. */
    @Test
    void theSameRequestTwiceIsOneOrder() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        UUID key = UUID.randomUUID();
        JsonNode first = placed(checkout(buyer, key, "149.00"));
        // Whatever the cart has become by then.
        setPrice(variant, "101.00");

        assertThat(placed(checkout(buyer, key, "149.00"))).isEqualTo(first);

        assertThat(orderCount(buyer)).isEqualTo(1);
        assertThat(stock(variant)).isEqualTo(4);
    }

    @Test
    void theRepeatedRequestAnswersWithTheOrderAsItIsNow() {
        inCart(buyer, variant("100.00", 5), 1);
        UUID key = UUID.randomUUID();
        String number = number(placed(checkout(buyer, key, "149.00")));
        markPaid(number);

        JsonNode repeated = placed(checkout(buyer, key, "149.00"));

        assertThat(number(repeated)).isEqualTo(number);
        assertThat(repeated.path("payment").path("state").asString()).isEqualTo("PAID");
    }

    @Test
    void theSameKeyWithAnotherRequestIsRefused() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        UUID key = UUID.randomUUID();
        placed(checkout(buyer, key, "149.00"));

        assertProblem(
                checkoutWith(buyer, key.toString(), body(buyer.addressId(), null, "Not", "149.00")),
                422,
                "IDEMPOTENCY_KEY_REUSED");
        assertThat(stock(variant)).isEqualTo(4);
    }

    @Test
    void keysBelongToTheirCustomer() {
        UUID key = UUID.randomUUID();
        Buyer other = buyer();
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        inCart(other, variant, 1);

        String mine = number(placed(checkout(buyer, key, "149.00")));

        assertThat(number(placed(checkout(other, key, "149.00")))).isNotEqualTo(mine);
    }

    @Test
    void aKeyCanBeUsedAgainAfterAnError() {
        inCart(buyer, variant("100.00", 5), 1);
        UUID key = UUID.randomUUID();
        assertProblem(checkout(buyer, key, "1.00"), 409, "CHECKOUT_TOTAL_CHANGED");

        placed(checkout(buyer, key, "149.00"));
    }

    /** Acceptance criterion 9. */
    @Test
    void aNewCheckoutReplacesTheUnpaidOrder() {
        UUID last = variant("100.00", 1);
        inCart(buyer, last, 1);
        String first = number(placed(checkout("149.00")));
        assertThat(stock(last)).isZero();
        clock.advance(Duration.ofSeconds(1));

        String second = number(placed(checkout("149.00")));

        assertThat(second).isNotEqualTo(first);
        assertThat(status(first)).isEqualTo("CANCELLED");
        assertThat(history(first))
                .containsExactly("->PENDING_PAYMENT - customer", "PENDING_PAYMENT>CANCELLED REPLACED customer");
        assertThat(status(second)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(last)).isZero();
    }

    @Test
    void theReplacedOrderGivesBackWhatTheNewOneDoesNotTake() {
        UUID kept = variant("100.00", 10);
        UUID dropped = variant("50.00", 10);
        UUID added = variant("30.00", 10);
        inCart(buyer, kept, 3);
        inCart(buyer, dropped, 2);
        placed(checkout("449.00"));
        jdbc.sql("UPDATE shop.cart_items SET quantity = 1 WHERE variant_id = :id")
                .param("id", kept)
                .update();
        jdbc.sql("DELETE FROM shop.cart_items WHERE variant_id = :id")
                .param("id", dropped)
                .update();
        inCart(buyer, added, 4);

        placed(checkout("269.00"));

        assertThat(stock(kept)).isEqualTo(9);
        assertThat(stock(dropped)).isEqualTo(10);
        assertThat(stock(added)).isEqualTo(6);
    }

    /** Ordering again and again without paying would keep the stock away from everyone else. */
    @Test
    void aCustomerWithTooManyUnpaidOrdersHasToWait() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String cancelled = number(placed(checkout("149.00")));
        ok(cancel(cancelled));
        clock.advance(Duration.ofMinutes(10));
        placed(checkout("149.00"));
        clock.advance(Duration.ofMinutes(10));
        String pending = number(placed(checkout("149.00")));

        MvcTestResult refused = checkout("149.00");

        assertProblem(refused, 429, "CHECKOUT_TOO_MANY_UNPAID_ORDERS");
        assertThat(refused).containsHeader(HttpHeaders.RETRY_AFTER);
        assertThat(status(pending)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(4);
        // Others are not held back.
        Buyer other = buyer();
        inCart(other, variant, 1);
        placed(checkout(other, UUID.randomUUID(), "149.00"));
        // The oldest of the three leaves the window, one hour after it was placed.
        clock.advance(Duration.ofMinutes(41));
        placed(checkout("149.00"));
    }

    @Test
    void paidOrdersDoNotCountAsUnpaid() {
        inCart(buyer, variant("100.00", 10), 1);
        for (int i = 0; i < 4; i++) {
            markPaid(number(placed(checkout("149.00"))));
        }
    }

    @Test
    void aFailedCheckoutKeepsTheUnpaidOrder() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 2);
        String number = number(placed(checkout("249.00")));
        setPrice(variant, "120.00");

        assertProblem(checkout("249.00"), 409, "CHECKOUT_TOTAL_CHANGED");

        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(history(number)).hasSize(1);
        assertThat(stock(variant)).isEqualTo(3);
    }

    /** Acceptance criterion 14, the part of checkout. */
    @Test
    void anOrderBeingPaidIsNotReplaced() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        String number = number(placed(checkout("149.00")));
        startCapture(number);

        assertProblem(checkout("149.00"), 409, "PAYMENT_IN_PROGRESS");

        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(variant)).isEqualTo(4);
    }

    /** Acceptance criterion 17. */
    @Test
    void needsAVerifiedAccount() {
        inCart(buyer, variant("100.00", 5), 1);

        assertProblem(mvc.post().uri(CHECKOUT).exchange(), 401, "AUTH_UNAUTHENTICATED");

        setUser("email_verified_at = NULL");
        assertProblem(checkout("149.00"), 409, "CHECKOUT_EMAIL_NOT_VERIFIED");
        setUser("email_verified_at = now(), status = 'BANNED'");
        assertProblem(checkout("149.00"), 403, "AUTH_ACCOUNT_DISABLED");
        setUser("status = 'DELETED', deleted_at = now()");
        assertProblem(checkout("149.00"), 401, "AUTH_UNAUTHENTICATED");
        assertThat(orderCount(buyer)).isZero();
    }

    @Test
    void takesOnlyTheCustomersOwnAddresses() {
        UUID variant = variant("100.00", 5);
        inCart(buyer, variant, 1);
        UUID foreign = buyer().addressId();
        String key = UUID.randomUUID().toString();

        assertFieldErrors(
                checkoutWith(buyer, key, body(foreign, null, null, "149.00")),
                tuple("shippingAddressId", "ADDRESS_NOT_FOUND"));
        assertFieldErrors(
                checkoutWith(buyer, key, body(buyer.addressId(), foreign, null, "149.00")),
                tuple("billingAddressId", "ADDRESS_NOT_FOUND"));
        assertFieldErrors(
                checkoutWith(buyer, key, body(UUID.randomUUID(), null, null, "149.00")),
                tuple("shippingAddressId", "ADDRESS_NOT_FOUND"));
        assertThat(stock(variant)).isEqualTo(5);
    }

    /** Acceptance criterion 24. */
    @Test
    void bothTextsHaveToBeAccepted() {
        inCart(buyer, variant("100.00", 5), 1);
        String key = UUID.randomUUID().toString();
        String valid = body(buyer.addressId(), null, null, "149.00");

        assertFieldErrors(
                checkoutWith(
                        buyer,
                        key,
                        valid.replace("\"preInformationAccepted\":true", "\"preInformationAccepted\":false")),
                tuple("preInformationAccepted", "AssertTrue"));
        assertFieldErrors(
                checkoutWith(buyer, key, valid.replace("\"distanceSalesAccepted\":true,", "")),
                tuple("distanceSalesAccepted", "NotNull"));
        assertThat(orderCount(buyer)).isZero();
    }

    @Test
    void checksTheOtherFields() {
        String key = UUID.randomUUID().toString();

        assertFieldErrors(
                checkoutWith(buyer, key, "{\"preInformationAccepted\":true,\"distanceSalesAccepted\":true}"),
                tuple("shippingAddressId", "NotNull"),
                tuple("expectedTotal", "NotNull"));
        assertFieldErrors(
                checkoutWith(buyer, key, body(buyer.addressId(), null, "x".repeat(501), "149.00")),
                tuple("customerNote", "Size"));
        for (String hidden : List.of("\\u0000", "\\n", "\\u202e")) {
            assertFieldErrors(
                    checkoutWith(buyer, key, body(buyer.addressId(), null, "a" + hidden + "b", "149.00")),
                    tuple("customerNote", "NOTE_INVALID_CHARACTERS"));
        }
    }

    @Test
    void takesTheLongestNote() {
        inCart(buyer, variant("100.00", 5), 1);
        String note = "🐝".repeat(250);

        JsonNode order = placed(
                checkoutWith(buyer, UUID.randomUUID().toString(), body(buyer.addressId(), null, note, "149.00")));

        assertThat(order.path("customerNote").asString()).isEqualTo(note);
    }

    @Test
    void needsAnIdempotencyKey() {
        String body = body(buyer.addressId(), null, null, "149.00");

        assertProblem(checkoutWith(buyer, null, body), 400, "VALIDATION_FAILED");
        assertProblem(checkoutWith(buyer, "", body), 400, "VALIDATION_FAILED");
        assertProblem(checkoutWith(buyer, "abc", body), 400, "VALIDATION_FAILED");
    }

    /** Spec §5.8. */
    @Test
    void isLimitedPerCustomer() {
        clock.freeze();
        for (int i = 0; i < 20; i++) {
            assertProblem(checkout("149.00"), 409, "CHECKOUT_CART_EMPTY");
        }

        MvcTestResult refused = checkout("149.00");

        assertProblem(refused, 429, "RATE_LIMITED");
        assertThat(refused).containsHeader(HttpHeaders.RETRY_AFTER);
        assertProblem(checkout(buyer(), UUID.randomUUID(), "149.00"), 409, "CHECKOUT_CART_EMPTY");
    }

    /** Acceptance criterion 21, the part of checkout. */
    @Test
    void refusesForeignOrigins() {
        assertThat(mvc.post()
                        .uri(CHECKOUT)
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(buyer.id()))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(buyer.addressId(), null, null, "149.00"))
                        .exchange())
                .hasStatus(403);
        assertThat(mvc.method(HttpMethod.OPTIONS)
                        .uri(CHECKOUT)
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "idempotency-key,content-type")
                        .exchange())
                .hasStatusOk();
    }

    private void setUser(String assignments) {
        jdbc.sql("UPDATE shop.users SET " + assignments + " WHERE id = :id")
                .param("id", buyer.id())
                .update();
    }
}
