package com.kovan.shop.ordering.infrastructure;

import com.kovan.shop.common.domain.ShopTime;
import com.kovan.shop.common.infrastructure.persistence.LikePattern;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.domain.AdminOrderFilter;
import com.kovan.shop.ordering.domain.AdminOrderSummary;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The admin's list of all orders (spec F5 §5.1): one statement for the page and one for the total, whatever the page
 * size.
 */
@Repository
public class AdminOrderQueries {

    /** Far enough to hold every order, and near enough for Postgres to take any day in between. */
    private static final LocalDate FIRST_DAY = LocalDate.of(2000, 1, 1);

    private static final LocalDate LAST_DAY = LocalDate.of(9999, 12, 30);

    /** Leaves out the orders that ended without ever being paid. Needs the alias {@code o}. */
    static final String NOT_CLOSED_UNPAID = "(o.status NOT IN ('EXPIRED', 'CANCELLED') OR o.paid_at IS NOT NULL)";

    private final JdbcClient jdbc;

    AdminOrderQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Newest first. */
    public Page<AdminOrderSummary> find(AdminOrderFilter filter, Pageable page) {
        Map<String, Object> params = new HashMap<>();
        String where = where(filter, params);
        long total = jdbc.sql("SELECT count(*) FROM shop.orders o " + where)
                .params(params)
                .query(Long.class)
                .single();
        params.put("limit", page.getPageSize());
        params.put("offset", page.getOffset());
        List<AdminOrderSummary> content = jdbc.sql(
                        """
                        SELECT o.order_number, o.placed_at, o.status, o.shipping_address ->> 'fullName' AS recipient_name,
                               (SELECT sum(i.quantity) FROM shop.order_items i WHERE i.order_id = o.id) AS item_count,
                               o.grand_total, o.refund_started_at IS NOT NULL AS refund_open
                        FROM shop.orders o
                        """ + where + "\nORDER BY o.placed_at DESC, o.id LIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, row) -> new AdminOrderSummary(
                        rs.getString("order_number"),
                        rs.getObject("placed_at", OffsetDateTime.class).toInstant(),
                        OrderStatus.valueOf(rs.getString("status")),
                        rs.getString("recipient_name"),
                        rs.getInt("item_count"),
                        rs.getBigDecimal("grand_total"),
                        rs.getBoolean("refund_open")))
                .list();
        return new PageImpl<>(content, page, total);
    }

    private static String where(AdminOrderFilter filter, Map<String, Object> params) {
        StringBuilder where = new StringBuilder("WHERE ");
        if (filter.statuses().isEmpty()) {
            where.append(NOT_CLOSED_UNPAID);
        } else {
            where.append("o.status IN (:statuses)");
            params.put("statuses", filter.statuses().stream().map(Enum::name).toList());
        }
        if (filter.from() != null) {
            where.append("\n  AND o.placed_at >= :from");
            params.put("from", startOf(filter.from()));
        }
        if (filter.to() != null) {
            where.append("\n  AND o.placed_at < :until");
            params.put("until", startOf(within(filter.to()).plusDays(1)));
        }
        if (filter.userId() != null) {
            where.append("\n  AND o.user_id = :userId");
            params.put("userId", filter.userId());
        }
        if (filter.refundOpen()) {
            where.append("\n  AND o.refund_started_at IS NOT NULL");
        }
        if (filter.q() != null) {
            // Accents are folded as in the catalog's search: that also makes one letter of I, İ, ı and i.
            where.append("""

                      AND (o.order_number LIKE '%' || upper(:q) || '%' ESCAPE '!'
                           OR shop.immutable_unaccent(lower(o.shipping_address ->> 'fullName'))
                              LIKE '%' || shop.immutable_unaccent(lower(:q)) || '%' ESCAPE '!')""");
            params.put("q", LikePattern.escape(filter.q()));
        }
        return where.toString();
    }

    private static OffsetDateTime startOf(LocalDate day) {
        return within(day).atStartOfDay(ShopTime.ZONE).toOffsetDateTime();
    }

    private static LocalDate within(LocalDate day) {
        if (day.isBefore(FIRST_DAY)) {
            return FIRST_DAY;
        }
        return day.isAfter(LAST_DAY) ? LAST_DAY : day;
    }
}
