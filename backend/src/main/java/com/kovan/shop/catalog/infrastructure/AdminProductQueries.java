package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.AdminProductStatus;
import com.kovan.shop.catalog.domain.ProductType;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ImageRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.PageRows;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The admin product list (spec F2 §6) as native SQL: one statement for the page and one for the total, whatever the
 * page size. Inactive products and categories are included. Rows without a tr translation (which the API never
 * creates) are left out, because the list shows the tr name.
 */
@Repository
public class AdminProductQueries {

    /** Escape character of the LIKE patterns; the user's input is escaped with it. */
    private static final char ESCAPE = '!';

    private static final String FROM = """
            FROM shop.products p
            JOIN shop.product_translations pt ON pt.product_id = p.id AND pt.locale = :locale
            JOIN shop.category_translations ct ON ct.category_id = p.category_id AND ct.locale = :locale
            """;

    private final JdbcClient jdbc;

    AdminProductQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * A row of the admin list.
     *
     * @param totalStock stock of the active variants
     * @param outOfStockVariantCount active variants with no stock
     */
    public record AdminProductRow(
            UUID id,
            String name,
            String slug,
            ProductType productType,
            UUID categoryId,
            String categoryName,
            boolean active,
            boolean featured,
            int variantCount,
            long totalStock,
            int outOfStockVariantCount,
            ImageRow cover,
            Instant updatedAt,
            long version) {}

    /**
     * Newest first.
     *
     * @param q part of the accent and case folded name, or of the SKU of any variant; null for all
     * @param categoryId null for all
     */
    public PageRows<AdminProductRow> findProducts(
            String q, UUID categoryId, AdminProductStatus status, int page, int size) {
        Map<String, Object> params = new HashMap<>();
        params.put("locale", StorefrontQueries.LOCALE);
        StringBuilder where = new StringBuilder("WHERE true");
        if (q != null) {
            where.append("""

                      AND (shop.immutable_unaccent(lower(pt.name)) LIKE '%' || shop.immutable_unaccent(lower(:q)) || '%' ESCAPE '!'
                           OR EXISTS (SELECT 1 FROM shop.product_variants qv
                                      WHERE qv.product_id = p.id AND qv.sku LIKE '%' || upper(:q) || '%' ESCAPE '!'))""");
            params.put("q", escapeLike(q));
        }
        if (categoryId != null) {
            where.append("\n  AND p.category_id = :categoryId");
            params.put("categoryId", categoryId);
        }
        switch (status) {
            case all -> {}
            case active -> where.append("\n  AND p.is_active");
            case inactive -> where.append("\n  AND NOT p.is_active");
            case out_of_stock -> where.append("""

                      AND NOT EXISTS (SELECT 1 FROM shop.product_variants ov
                                      WHERE ov.product_id = p.id AND ov.is_active AND ov.stock_quantity > 0)""");
        }
        where.append('\n');
        params.put("limit", size);
        params.put("offset", (long) page * size);
        List<AdminProductRow> content = jdbc.sql(
                        """
                        SELECT p.id, pt.name, pt.slug, p.product_type, p.category_id, ct.name AS category_name,
                               p.is_active, p.is_featured, vs.variant_count, vs.total_stock, vs.out_of_stock_count,
                               cover.id AS cover_id, cover.storage_key AS cover_key, cover.alt_text AS cover_alt_text,
                               cover.sort_order AS cover_sort_order, p.updated_at, p.version
                        """ + FROM + """
                        CROSS JOIN LATERAL (
                            SELECT count(*) AS variant_count,
                                   coalesce(sum(v.stock_quantity) FILTER (WHERE v.is_active), 0) AS total_stock,
                                   count(*) FILTER (WHERE v.is_active AND v.stock_quantity = 0) AS out_of_stock_count
                            FROM shop.product_variants v WHERE v.product_id = p.id) vs
                        LEFT JOIN LATERAL (
                            SELECT i.id, i.storage_key, i.alt_text, i.sort_order FROM shop.product_images i
                            WHERE i.product_id = p.id ORDER BY i.sort_order LIMIT 1) cover ON true
                        """ + where + "ORDER BY p.created_at DESC, p.id\nLIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, row) -> {
                    UUID coverId = rs.getObject("cover_id", UUID.class);
                    return new AdminProductRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("name"),
                            rs.getString("slug"),
                            ProductType.valueOf(rs.getString("product_type")),
                            rs.getObject("category_id", UUID.class),
                            rs.getString("category_name"),
                            rs.getBoolean("is_active"),
                            rs.getBoolean("is_featured"),
                            rs.getInt("variant_count"),
                            rs.getLong("total_stock"),
                            rs.getInt("out_of_stock_count"),
                            coverId == null
                                    ? null
                                    : new ImageRow(
                                            coverId,
                                            rs.getString("cover_key"),
                                            rs.getString("cover_alt_text"),
                                            rs.getInt("cover_sort_order")),
                            rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                            rs.getLong("version"));
                })
                .list();
        long total = jdbc.sql("SELECT count(*)\n" + FROM + where)
                .params(params)
                .query(Long.class)
                .single();
        return new PageRows<>(content, total);
    }

    /** The user's text is matched literally: the LIKE wildcards and the escape character are escaped. */
    static String escapeLike(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if (ch == ESCAPE || ch == '%' || ch == '_') {
                escaped.append(ESCAPE);
            }
            escaped.append(ch);
        }
        return escaped.toString();
    }
}
