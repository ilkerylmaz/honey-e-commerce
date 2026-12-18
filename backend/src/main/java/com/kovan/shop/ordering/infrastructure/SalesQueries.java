package com.kovan.shop.ordering.infrastructure;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.common.domain.ShopTime;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.SalesOverview.Attention;
import com.kovan.shop.ordering.SalesOverview.DailyRevenue;
import com.kovan.shop.ordering.SalesOverview.RecentOrder;
import com.kovan.shop.ordering.SalesOverview.StatusCount;
import com.kovan.shop.ordering.SalesOverview.TopVariant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The sales figures (spec F5 §5.6), one statement each. Days are those of Istanbul, {@code to} included. */
@Repository
public class SalesQueries {

    /** An order whose money the shop has kept. */
    private static final String SOLD = """
            o.paid_at >= :from AND o.paid_at < :until AND o.status NOT IN ('CANCELLED', 'REFUNDED')
            """;

    private final JdbcClient jdbc;

    SalesQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Only the days on which something was sold, in no particular order. */
    public List<DailyRevenue> dailyRevenue(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT (o.paid_at AT TIME ZONE :zone)::date AS day, sum(o.grand_total) AS revenue,
                               count(*) AS order_count
                        FROM shop.orders o WHERE
                        """ + SOLD + "GROUP BY 1")
                .param("zone", ShopTime.ZONE.getId())
                .param("from", startOf(from))
                .param("until", startOf(to.plusDays(1)))
                .query((rs, row) -> new DailyRevenue(
                        rs.getObject("day", LocalDate.class), rs.getBigDecimal("revenue"), rs.getInt("order_count")))
                .list();
    }

    /** Of the orders placed on these days; only the statuses that occur, in no particular order. */
    public List<StatusCount> statusCounts(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT o.status, count(*) AS order_count FROM shop.orders o
                        WHERE o.placed_at >= :from AND o.placed_at < :until GROUP BY o.status
                        """)
                .param("from", startOf(from))
                .param("until", startOf(to.plusDays(1)))
                .query((rs, row) ->
                        new StatusCount(OrderStatus.valueOf(rs.getString("status")), rs.getInt("order_count")))
                .list();
    }

    public Attention attention() {
        return jdbc.sql("""
                        SELECT (SELECT count(*) FROM shop.orders WHERE status = 'PAID') AS to_prepare,
                               (SELECT count(*) FROM shop.orders WHERE status = 'PREPARING') AS to_ship,
                               (SELECT count(*) FROM shop.orders WHERE refund_started_at IS NOT NULL) AS open_refunds
                        """)
                .query((rs, row) ->
                        new Attention(rs.getInt("to_prepare"), rs.getInt("to_ship"), rs.getInt("open_refunds")))
                .single();
    }

    /** Most pieces first. Name and size are those of the latest of these orders: each order has its own copy. */
    public List<TopVariant> topVariants(LocalDate from, LocalDate to, int limit) {
        return jdbc.sql("""
                        WITH sold AS (
                            SELECT i.*, o.placed_at FROM shop.orders o JOIN shop.order_items i ON i.order_id = o.id
                            WHERE
                        """ + SOLD + """
                        ), top AS (
                            SELECT variant_id, sum(quantity) AS pieces, sum(line_total) AS revenue FROM sold
                            GROUP BY variant_id ORDER BY pieces DESC, revenue DESC, variant_id LIMIT :limit
                        )
                        SELECT t.variant_id, t.pieces, t.revenue, latest.product_name, latest.weight_grams,
                               latest.volume_ml, latest.packaging
                        FROM top t
                        CROSS JOIN LATERAL (
                            SELECT s.product_name, s.weight_grams, s.volume_ml, s.packaging FROM sold s
                            WHERE s.variant_id = t.variant_id ORDER BY s.placed_at DESC, s.id LIMIT 1) latest
                        ORDER BY t.pieces DESC, t.revenue DESC, t.variant_id
                        """)
                .param("from", startOf(from))
                .param("until", startOf(to.plusDays(1)))
                .param("limit", limit)
                .query((rs, row) -> {
                    String packaging = rs.getString("packaging");
                    return new TopVariant(
                            rs.getObject("variant_id", UUID.class),
                            rs.getString("product_name"),
                            rs.getObject("weight_grams", Integer.class),
                            rs.getObject("volume_ml", Integer.class),
                            packaging == null ? null : Packaging.valueOf(packaging),
                            rs.getInt("pieces"),
                            rs.getBigDecimal("revenue"));
                })
                .list();
    }

    /** Newest first, the same orders as in the admin's list without a filter. */
    public List<RecentOrder> recentOrders(int limit) {
        return jdbc.sql("SELECT o.order_number, o.placed_at, o.status, o.grand_total FROM shop.orders o WHERE "
                        + AdminOrderQueries.NOT_CLOSED_UNPAID + " ORDER BY o.placed_at DESC, o.id LIMIT :limit")
                .param("limit", limit)
                .query((rs, row) -> new RecentOrder(
                        rs.getString("order_number"),
                        rs.getObject("placed_at", OffsetDateTime.class).toInstant(),
                        OrderStatus.valueOf(rs.getString("status")),
                        rs.getBigDecimal("grand_total")))
                .list();
    }

    private static OffsetDateTime startOf(LocalDate day) {
        return day.atStartOfDay(ShopTime.ZONE).toOffsetDateTime();
    }
}
