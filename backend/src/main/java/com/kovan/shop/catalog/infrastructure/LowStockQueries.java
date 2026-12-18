package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.LowStock;
import com.kovan.shop.catalog.Packaging;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** {@link LowStock}: one statement for the variants and one for their number. */
@Repository
public class LowStockQueries {

    private static final String LOW = """
            FROM shop.product_variants v
            JOIN shop.products p ON p.id = v.product_id
            JOIN shop.categories c ON c.id = p.category_id
            JOIN shop.product_translations pt ON pt.product_id = p.id AND pt.locale = :locale
            WHERE v.is_active AND p.is_active AND c.is_active AND v.stock_quantity <= v.low_stock_threshold
            """;

    private final JdbcClient jdbc;

    LowStockQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param limit the most variants to list; the total has no limit */
    public LowStock find(int limit) {
        int total = jdbc.sql("SELECT count(*)\n" + LOW)
                .param("locale", StorefrontQueries.LOCALE)
                .query(Integer.class)
                .single();
        List<LowStock.Variant> variants = jdbc.sql("""
                        SELECT v.id, v.product_id, v.sku, pt.name, v.weight_grams, v.volume_ml, v.packaging,
                               v.stock_quantity, v.low_stock_threshold
                        """ + LOW + "ORDER BY v.stock_quantity, pt.name, v.sku LIMIT :limit")
                .param("locale", StorefrontQueries.LOCALE)
                .param("limit", limit)
                .query((rs, row) -> {
                    String packaging = rs.getString("packaging");
                    return new LowStock.Variant(
                            rs.getObject("id", UUID.class),
                            rs.getObject("product_id", UUID.class),
                            rs.getString("sku"),
                            rs.getString("name"),
                            rs.getObject("weight_grams", Integer.class),
                            rs.getObject("volume_ml", Integer.class),
                            packaging == null ? null : Packaging.valueOf(packaging),
                            rs.getInt("stock_quantity"),
                            rs.getInt("low_stock_threshold"));
                })
                .list();
        return new LowStock(total, variants);
    }
}
