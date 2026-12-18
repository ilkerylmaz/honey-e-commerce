package com.kovan.shop.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.ProductRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import com.kovan.shop.catalog.StatementCounter;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.common.domain.ShopTime;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.OrderingApiTest;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * The dashboard (spec F5 §5.6). Acceptance criteria 23 and 28. It shows the whole shop, so every test starts without
 * orders and without variants on sale, in a transaction that is rolled back.
 */
@Transactional
@Import(StatementCounter.Config.class)
class DashboardTest extends OrderingApiTest {

    private static final String DASHBOARD = "/api/v1/admin/dashboard";
    private static final LocalTime NOON = LocalTime.NOON;

    private LocalDate today;
    private UUID honey;

    @BeforeEach
    void emptyShop() {
        jdbc.sql("TRUNCATE shop.orders CASCADE").update();
        jdbc.sql("UPDATE shop.product_variants SET is_active = false").update();
        clock.freeze();
        today = LocalDate.ofInstant(clock.instant(), ShopTime.ZONE);
        honey = variant("100.00", 50);
    }

    // --- sales ---

    @Test
    void aShopWithoutOrdersHasZeros() {
        JsonNode dashboard = dashboard();

        for (String period : List.of("today", "last7Days", "last30Days")) {
            assertPeriod(dashboard, period, "0.00", 0, null);
        }
        assertThat(dashboard.path("dailyRevenue").findValuesAsString("revenue"))
                .hasSize(30)
                .containsOnly("0.00");
        assertThat(dashboard.path("statusCounts").findValuesAsString("count"))
                .hasSize(OrderStatus.values().length)
                .containsOnly("0");
        assertThat(dashboard.path("attention").toString())
                .isEqualTo("{\"toPrepare\":0,\"toShip\":0,\"openRefunds\":0}");
        assertThat(dashboard.path("topVariants").isEmpty()).isTrue();
        assertThat(dashboard.path("recentOrders").isEmpty()).isTrue();
        assertThat(dashboard.path("lowStock").path("total").asInt()).isZero();
        assertThat(dashboard.path("lowStock").path("variants").isEmpty()).isTrue();
    }

    @Test
    void periodsEndWithTodayAndAverageTheirOrders() {
        paid(today, "100.00");
        paid(today, "50.01");
        paid(today.minusDays(6), "200.00");
        paid(today.minusDays(7), "300.00");
        paid(today.minusDays(29), "400.00");
        paid(today.minusDays(30), "5000.00");

        JsonNode dashboard = dashboard();

        assertPeriod(dashboard, "today", "150.01", 2, "75.01");
        assertPeriod(dashboard, "last7Days", "350.01", 3, "116.67");
        assertPeriod(dashboard, "last30Days", "1050.01", 5, "210.00");
    }

    /** Istanbul is three hours ahead of UTC: both orders are on the same UTC day. */
    @Test
    void minutesAroundMidnightInIstanbulAreDifferentDays() {
        LocalDate day = today.minusDays(3);
        order(OrderStatus.PAID, at(day, LocalTime.of(23, 59)), "10.00");
        order(OrderStatus.PAID, at(day.plusDays(1), LocalTime.of(0, 1)), "20.00");

        JsonNode days = dashboard().path("dailyRevenue");

        assertThat(days.findValuesAsString("day"))
                .containsExactlyElementsOf(today.minusDays(29)
                        .datesUntil(today.plusDays(1))
                        .map(LocalDate::toString)
                        .toList());
        assertThat(days.valueStream()
                        .filter(entry -> entry.path("orderCount").asInt() > 0)
                        .map(entry -> entry.path("day").asString() + " "
                                + entry.path("revenue").asString()))
                .containsExactly(day + " 10.00", day.plusDays(1) + " 20.00");
        assertThat(days.get(0).path("revenue").asString()).isEqualTo("0.00");
    }

    @Test
    void onlyMoneyTheShopKeptIsRevenue() {
        for (OrderStatus status : OrderStatus.values()) {
            order(status, at(today, NOON), "10.00");
        }
        unpaidCancelled();

        JsonNode dashboard = dashboard();

        // PAID, PREPARING, SHIPPED and DELIVERED
        assertPeriod(dashboard, "today", "40.00", 4, "10.00");
        assertThat(dashboard.path("topVariants").get(0).path("quantity").asInt())
                .isEqualTo(4);
    }

    /** Revenue goes by the day of the payment, however late the order is delivered or refunded. */
    @Test
    void aRefundLowersTheDayOfThePayment() {
        LocalDate day = today.minusDays(5);
        String number = order(OrderStatus.DELIVERED, at(day, NOON), "70.00");
        paid(day, "30.00");
        assertThat(revenueOf(day)).isEqualTo("100.00");

        jdbc.sql("UPDATE shop.orders SET status = 'REFUNDED', refunded_at = :now WHERE order_number = :number")
                .param("now", now().atOffset(ZoneOffset.UTC))
                .param("number", number)
                .update();

        assertThat(revenueOf(day)).isEqualTo("30.00");
    }

    private String revenueOf(LocalDate day) {
        return dashboard()
                .path("dailyRevenue")
                .valueStream()
                .filter(entry -> entry.path("day").asString().equals(day.toString()))
                .findFirst()
                .orElseThrow()
                .path("revenue")
                .asString();
    }

    @Test
    void statusesOfTheOrdersPlacedInTheLast30Days() {
        for (OrderStatus status : OrderStatus.values()) {
            order(status, at(today.minusDays(29), LocalTime.of(0, 1)), "10.00");
            if (status != OrderStatus.PENDING_PAYMENT) {
                order(status, at(today.minusDays(30), LocalTime.of(23, 59)), "10.00");
            }
        }
        order(OrderStatus.EXPIRED, at(today, NOON), "10.00");

        JsonNode counts = dashboard().path("statusCounts");

        assertThat(counts.findValuesAsString("status"))
                .containsExactlyElementsOf(
                        Arrays.stream(OrderStatus.values()).map(Enum::name).toList());
        assertThat(counts.valueStream()
                        .filter(entry -> entry.path("count").asInt() != 1)
                        .map(JsonNode::toString))
                .containsExactly("{\"status\":\"EXPIRED\",\"count\":2}");
    }

    @Test
    void whatWaitsIsCountedHoweverOldItIs() {
        LocalDate longAgo = today.minusDays(400);
        paid(longAgo, "10.00");
        String open = paid(today, "10.00");
        order(OrderStatus.PREPARING, at(longAgo, NOON), "10.00");
        order(OrderStatus.SHIPPED, at(longAgo, NOON), "10.00");
        String returned = order(OrderStatus.DELIVERED, at(longAgo, NOON), "10.00");
        jdbc.sql("UPDATE shop.orders SET refund_started_at = now() WHERE order_number IN (:numbers)")
                .param("numbers", List.of(open, returned))
                .update();

        JsonNode attention = dashboard().path("attention");

        assertThat(attention.path("toPrepare").asInt()).isEqualTo(2);
        assertThat(attention.path("toShip").asInt()).isEqualTo(1);
        assertThat(attention.path("openRefunds").asInt()).isEqualTo(2);
    }

    // --- top variants ---

    @Test
    void mostPiecesFirstAtMostFive() {
        List<UUID> variants = IntStream.rangeClosed(1, 6)
                .mapToObj(index -> {
                    UUID variant = variant("10.00", 50);
                    String number = paid(today.minusDays(index), "500.00");
                    line(number, variant, "Bal " + index, 250, index, "10.00");
                    return variant;
                })
                .toList();
        line(paid(today.minusDays(30), "500.00"), variants.getFirst(), "Eski", 250, 40, "10.00");

        JsonNode top = dashboard().path("topVariants");

        assertThat(top.findValuesAsString("productName")).containsExactly("Bal 6", "Bal 5", "Bal 4", "Bal 3", "Bal 2");
        assertThat(top.findValuesAsString("quantity")).containsExactly("6", "5", "4", "3", "2");
        assertThat(top.get(0).path("revenue").asString()).isEqualTo("60.00");
        assertThat(top.get(0).path("variantId").asString())
                .isEqualTo(variants.getLast().toString());
    }

    /** One variant in several orders is one entry, called as in the latest one. */
    @Test
    void aVariantKeepsItsLatestName() {
        line(paid(today.minusDays(1), "500.00"), honey, "Yeni ad", 460, 1, "12.50");
        line(paid(today.minusDays(2), "500.00"), honey, "Eski ad", 450, 3, "10.00");

        JsonNode top = dashboard().path("topVariants");

        assertThat(top.size()).isEqualTo(1);
        assertThat(top.get(0).path("productName").asString()).isEqualTo("Yeni ad");
        assertThat(top.get(0).path("weightGrams").asInt()).isEqualTo(460);
        assertThat(top.get(0).path("packaging").asString()).isEqualTo("GLASS");
        assertThat(top.get(0).path("quantity").asInt()).isEqualTo(4);
        assertThat(top.get(0).path("revenue").asString()).isEqualTo("42.50");
    }

    // --- recent orders ---

    @Test
    void theTenNewestOrdersWithoutThoseClosedUnpaid() {
        List<String> numbers = IntStream.rangeClosed(1, 11)
                .mapToObj(index -> order(
                        index == 1 ? OrderStatus.CANCELLED : OrderStatus.PAID,
                        at(today.minusDays(index), NOON),
                        "10.00"))
                .toList();
        order(OrderStatus.EXPIRED, at(today, NOON), "10.00");
        unpaidCancelled();

        JsonNode recent = dashboard().path("recentOrders");

        assertThat(recent.findValuesAsString("number")).containsExactlyElementsOf(numbers.subList(0, 10));
        assertThat(recent.get(0).propertyNames())
                .as("nothing about the customer")
                .containsExactlyInAnyOrder("number", "placedAt", "status", "grandTotal");
        assertThat(recent.get(0).path("status").asString()).isEqualTo("CANCELLED");
        assertThat(recent.get(0).path("grandTotal").asString()).isEqualTo("10.00");
    }

    // --- low stock ---

    @Test
    void variantsOnSaleAtTheirThresholdOrBelow() {
        ProductRow product = fixtures.product(category.id())
                .name("Çam Balı")
                .variant(stocked(250, 5, 5, true))
                .variant(stocked(500, 0, 5, true))
                .variant(stocked(750, 6, 5, true))
                .variant(stocked(1000, 1, 5, false))
                .create();
        CategoryRow closed = fixtures.category(false, 0, "Kapalı");
        fixtures.product(closed.id()).variant(stocked(250, 1, 5, true)).create();
        fixtures.product(category.id())
                .active(false)
                .variant(stocked(250, 1, 5, true))
                .create();

        JsonNode low = dashboard().path("lowStock");

        assertThat(low.path("total").asInt()).isEqualTo(2);
        assertThat(low.path("variants").valueStream())
                .extracting(
                        variant -> variant.path("variantId").asString(),
                        variant -> variant.path("productId").asString(),
                        variant -> variant.path("productName").asString(),
                        variant -> variant.path("weightGrams").asInt(),
                        variant -> variant.path("stockQuantity").asInt(),
                        variant -> variant.path("lowStockThreshold").asInt())
                .containsExactly(
                        tuple(
                                product.variantIds().get(1).toString(),
                                product.id().toString(),
                                "Çam Balı",
                                500,
                                0,
                                5),
                        tuple(
                                product.variantIds().get(0).toString(),
                                product.id().toString(),
                                "Çam Balı",
                                250,
                                5,
                                5));
    }

    @Test
    void listsTheTenLowestStocksAndCountsAll() {
        for (int stock = 11; stock >= 0; stock--) {
            fixtures.product(category.id())
                    .variant(stocked(250, stock, 20, true))
                    .create();
        }

        JsonNode low = dashboard().path("lowStock");

        assertThat(low.path("total").asInt()).isEqualTo(12);
        assertThat(low.path("variants").findValuesAsString("stockQuantity"))
                .containsExactly("0", "1", "2", "3", "4", "5", "6", "7", "8", "9");
    }

    private static Variant stocked(int weight, int stock, int threshold, boolean active) {
        return new Variant(weight, null, null, "10.00", null, stock, threshold, active, weight);
    }

    // --- access and cost ---

    @Test
    void needsThePermission() {
        assertProblem(call(HttpMethod.GET, DASHBOARD, null), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(call(HttpMethod.GET, DASHBOARD, buyer), 403, "AUTH_ACCESS_DENIED");
        for (String permission : Permissions.ALL) {
            MvcTestResult result = get(permission);
            if (permission.equals(Permissions.DASHBOARD_READ)) {
                assertThat(result).hasStatusOk();
            } else {
                assertProblem(result, 403, "AUTH_ACCESS_DENIED");
            }
        }
    }

    @Test
    void costsTheSameForAnyNumberOfOrders() {
        int empty = StatementCounter.count(this::dashboard);
        for (int day = 0; day < 5; day++) {
            paid(today.minusDays(day), "10.00");
        }

        assertThat(StatementCounter.count(this::dashboard)).isEqualTo(empty).isEqualTo(7);
    }

    // --- helpers ---

    private JsonNode dashboard() {
        return ok(get(Permissions.DASHBOARD_READ));
    }

    private MvcTestResult get(String permission) {
        return mvc.get()
                .uri(DASHBOARD)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(buyer.id(), permission))
                .exchange();
    }

    /** @param average null for none */
    private static void assertPeriod(JsonNode dashboard, String name, String revenue, int orders, String average) {
        JsonNode period = dashboard.path("periods").path(name);
        assertThat(period.path("revenue").asString()).as(name).isEqualTo(revenue);
        assertThat(period.path("orderCount").asInt()).as(name).isEqualTo(orders);
        assertThat(period.path("averageOrder").asString(null)).as(name).isEqualTo(average);
    }

    private static Instant at(LocalDate day, LocalTime time) {
        return day.atTime(time).atZone(ShopTime.ZONE).toInstant();
    }

    private String paid(LocalDate day, String total) {
        return order(OrderStatus.PAID, at(day, NOON), total);
    }

    private void unpaidCancelled() {
        insert(OrderStatus.CANCELLED, at(today, NOON), false, "10.00");
    }

    private String order(OrderStatus status, Instant at, String total) {
        boolean paid = status != OrderStatus.PENDING_PAYMENT && status != OrderStatus.EXPIRED;
        return insert(status, at, paid, total);
    }

    /**
     * An order placed and, if at all, paid at that moment. One of 10.00 has one piece of {@link #honey}; to the others a
     * test adds the {@link #line} it needs.
     */
    private String insert(OrderStatus status, Instant at, boolean paid, String total) {
        boolean shipped =
                status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED || status == OrderStatus.REFUNDED;
        boolean delivered = status == OrderStatus.DELIVERED || status == OrderStatus.REFUNDED;
        boolean cancelled = status == OrderStatus.CANCELLED;
        String number = jdbc.sql("""
                        INSERT INTO shop.orders (order_number, user_id, status, currency, subtotal, shipping_fee, tax_total,
                                                 grand_total, shipping_tax_rate, shipping_address, billing_address,
                                                 checkout_key, checkout_request_hash, placed_at, reserved_until, paid_at,
                                                 cancelled_at, shipped_at, delivered_at, refunded_at)
                        VALUES ('KV-2026-' || lpad(nextval('shop.order_number_seq')::text, 6, '0'), :user, :status, 'TRY',
                                :total, 0, 0, :total, 20, '{}', '{}', gen_random_uuid(), repeat('0', 64), :at,
                                :at + interval '15 minutes', :paidAt, :cancelledAt, :shippedAt, :deliveredAt, :refundedAt)
                        RETURNING order_number
                        """)
                .param("user", buyer.id())
                .param("status", status.name())
                .param("total", new BigDecimal(total))
                .param("at", at.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("paidAt", paid ? at.atOffset(ZoneOffset.UTC) : null, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("cancelledAt", cancelled ? at.atOffset(ZoneOffset.UTC) : null, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("shippedAt", shipped ? at.atOffset(ZoneOffset.UTC) : null, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("deliveredAt", delivered ? at.atOffset(ZoneOffset.UTC) : null, Types.TIMESTAMP_WITH_TIMEZONE)
                .param(
                        "refundedAt",
                        status == OrderStatus.REFUNDED || (cancelled && paid)
                                ? at.plus(Duration.ofHours(1)).atOffset(ZoneOffset.UTC)
                                : null,
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .query(String.class)
                .single();
        if (total.equals("10.00")) {
            line(number, honey, "Kestane Balı", 250, 1, "10.00");
        }
        return number;
    }

    private void line(String number, UUID variant, String name, int weight, int quantity, String unitPrice) {
        BigDecimal price = new BigDecimal(unitPrice);
        jdbc.sql("""
                        INSERT INTO shop.order_items (order_id, variant_id, line_no, sku, product_name, product_slug,
                                                      weight_grams, packaging, unit_price, tax_rate, quantity, line_total,
                                                      tax_amount)
                        SELECT id, :variant, 1, 'SKU', :name, 'bal', :weight, 'GLASS', :price, 1, :quantity, :total, 0
                        FROM shop.orders WHERE order_number = :number
                        """)
                .param("variant", variant)
                .param("name", name)
                .param("weight", weight)
                .param("price", price)
                .param("quantity", quantity)
                .param("total", price.multiply(BigDecimal.valueOf(quantity)))
                .param("number", number)
                .update();
    }
}
