package com.kovan.shop.ordering;

import com.kovan.shop.catalog.Packaging;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * How the shop sells (spec F5 §5.6). Days are those of Istanbul, and every period ends with today. Revenue is the grand
 * total of the orders paid in the period, shipping included; orders cancelled or refunded since do not count, so a
 * refund lowers the day the order was paid on.
 *
 * @param dailyRevenue one entry for each of the last 30 days, oldest first
 * @param statusCounts one entry for every status: the orders placed in the last 30 days, paid or not
 * @param topVariants at most 5, sold in the last 30 days, the most pieces first
 * @param recentOrders at most 10, newest first, without those that were closed unpaid
 */
public record SalesOverview(
        Period today,
        Period last7Days,
        Period last30Days,
        List<DailyRevenue> dailyRevenue,
        List<StatusCount> statusCounts,
        Attention attention,
        List<TopVariant> topVariants,
        List<RecentOrder> recentOrders) {

    /** @param averageOrder revenue per order; null without orders */
    public record Period(BigDecimal revenue, int orderCount, BigDecimal averageOrder) {}

    public record DailyRevenue(LocalDate day, BigDecimal revenue, int orderCount) {}

    public record StatusCount(OrderStatus status, int count) {}

    /**
     * What waits for an admin, however old it is.
     *
     * @param toPrepare orders that are PAID
     * @param toShip orders that are PREPARING
     * @param openRefunds orders with a refund whose result is open; they are also in the numbers above
     */
    public record Attention(int toPrepare, int toShip, int openRefunds) {}

    /**
     * @param productName like the size, as it was in the latest of these orders
     * @param revenue of its order lines, without shipping
     */
    public record TopVariant(
            UUID variantId,
            String productName,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            int quantity,
            BigDecimal revenue) {}

    /** Nothing about the customer: whoever reads it need not be allowed to see the orders. */
    public record RecentOrder(String number, Instant placedAt, OrderStatus status, BigDecimal grandTotal) {}
}
