package com.kovan.shop.admin.api.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.kovan.shop.admin.application.Dashboard;
import com.kovan.shop.catalog.LowStock;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.SalesOverview;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The figures of the dashboard; {@link SalesOverview} and {@link LowStock} say what exactly is counted. */
public record DashboardResponse(
        @Schema(requiredMode = REQUIRED) DashboardPeriodsResponse periods,

        @Schema(requiredMode = REQUIRED, description = "The last 30 days, oldest first, also those without sales")
        List<DailyRevenueResponse> dailyRevenue,

        @Schema(
                requiredMode = REQUIRED,
                description = "Every status with the number of orders placed in the last 30 days")
        List<OrderStatusCountResponse> statusCounts,

        @Schema(requiredMode = REQUIRED, description = "Of all time")
        DashboardAttentionResponse attention,

        @Schema(requiredMode = REQUIRED, description = "Sold in the last 30 days, most pieces first, at most 5")
        List<TopVariantResponse> topVariants,

        @Schema(requiredMode = REQUIRED) LowStockResponse lowStock,

        @Schema(
                requiredMode = REQUIRED,
                description = "Newest first, at most 10, without orders that were closed unpaid")
        List<RecentOrderResponse> recentOrders) {

    public static DashboardResponse of(Dashboard dashboard) {
        SalesOverview sales = dashboard.sales();
        return new DashboardResponse(
                new DashboardPeriodsResponse(
                        SalesPeriodResponse.of(sales.today()),
                        SalesPeriodResponse.of(sales.last7Days()),
                        SalesPeriodResponse.of(sales.last30Days())),
                sales.dailyRevenue().stream()
                        .map(day -> new DailyRevenueResponse(day.day(), day.revenue(), day.orderCount()))
                        .toList(),
                sales.statusCounts().stream()
                        .map(count -> new OrderStatusCountResponse(count.status(), count.count()))
                        .toList(),
                new DashboardAttentionResponse(
                        sales.attention().toPrepare(),
                        sales.attention().toShip(),
                        sales.attention().openRefunds()),
                sales.topVariants().stream().map(TopVariantResponse::of).toList(),
                new LowStockResponse(
                        dashboard.lowStock().total(),
                        dashboard.lowStock().variants().stream()
                                .map(LowStockVariantResponse::of)
                                .toList()),
                sales.recentOrders().stream()
                        .map(order -> new RecentOrderResponse(
                                order.number(), order.placedAt(), order.status(), order.grandTotal()))
                        .toList());
    }

    /** Each one ends with today. */
    public record DashboardPeriodsResponse(
            @Schema(requiredMode = REQUIRED) SalesPeriodResponse today,
            @Schema(requiredMode = REQUIRED) SalesPeriodResponse last7Days,
            @Schema(requiredMode = REQUIRED) SalesPeriodResponse last30Days) {}

    public record SalesPeriodResponse(
            @Schema(requiredMode = REQUIRED) BigDecimal revenue,
            @Schema(requiredMode = REQUIRED) int orderCount,

            @Schema(description = "Revenue per order; null without orders")
            BigDecimal averageOrder) {

        static SalesPeriodResponse of(SalesOverview.Period period) {
            return new SalesPeriodResponse(period.revenue(), period.orderCount(), period.averageOrder());
        }
    }

    public record DailyRevenueResponse(
            @Schema(requiredMode = REQUIRED) LocalDate day,
            @Schema(requiredMode = REQUIRED) BigDecimal revenue,
            @Schema(requiredMode = REQUIRED) int orderCount) {}

    public record OrderStatusCountResponse(
            @Schema(requiredMode = REQUIRED) OrderStatus status,
            @Schema(requiredMode = REQUIRED) int count) {}

    public record DashboardAttentionResponse(
            @Schema(requiredMode = REQUIRED, description = "PAID orders")
            int toPrepare,

            @Schema(requiredMode = REQUIRED, description = "PREPARING orders")
            int toShip,

            @Schema(requiredMode = REQUIRED, description = "Orders with a refund whose result is open")
            int openRefunds) {}

    public record TopVariantResponse(
            @Schema(requiredMode = REQUIRED) UUID variantId,

            @Schema(requiredMode = REQUIRED, description = "As in the latest of these orders, like the size")
            String productName,

            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,

            @Schema(requiredMode = REQUIRED, description = "Pieces sold")
            int quantity,

            @Schema(requiredMode = REQUIRED, description = "Without shipping")
            BigDecimal revenue) {

        static TopVariantResponse of(SalesOverview.TopVariant variant) {
            return new TopVariantResponse(
                    variant.variantId(),
                    variant.productName(),
                    variant.weightGrams(),
                    variant.volumeMl(),
                    variant.packaging(),
                    variant.quantity(),
                    variant.revenue());
        }
    }

    /** Variants on sale at their low stock threshold or below. */
    public record LowStockResponse(
            @Schema(requiredMode = REQUIRED, description = "All of them, also those not listed")
            int total,

            @Schema(requiredMode = REQUIRED, description = "Least stock first, at most 10")
            List<LowStockVariantResponse> variants) {}

    public record LowStockVariantResponse(
            @Schema(requiredMode = REQUIRED) UUID variantId,
            @Schema(requiredMode = REQUIRED) UUID productId,
            @Schema(requiredMode = REQUIRED) String sku,
            @Schema(requiredMode = REQUIRED) String productName,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            @Schema(requiredMode = REQUIRED) int stockQuantity,
            @Schema(requiredMode = REQUIRED) int lowStockThreshold) {

        static LowStockVariantResponse of(LowStock.Variant variant) {
            return new LowStockVariantResponse(
                    variant.variantId(),
                    variant.productId(),
                    variant.sku(),
                    variant.productName(),
                    variant.weightGrams(),
                    variant.volumeMl(),
                    variant.packaging(),
                    variant.stockQuantity(),
                    variant.lowStockThreshold());
        }
    }

    public record RecentOrderResponse(
            @Schema(requiredMode = REQUIRED) String number,
            @Schema(requiredMode = REQUIRED) Instant placedAt,
            @Schema(requiredMode = REQUIRED) OrderStatus status,
            @Schema(requiredMode = REQUIRED) BigDecimal grandTotal) {}
}
