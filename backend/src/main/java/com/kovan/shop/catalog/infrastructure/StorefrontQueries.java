package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.CategoryRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.FilterValuesRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ImageRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.PageRows;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ProductDetailRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.ProductRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.VariantRow;
import com.kovan.shop.catalog.infrastructure.StorefrontRows.VariantSnapshotRow;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storefront reads (spec F2 §5, §5.1) as native SQL, so that a page of any size costs the same few statements: no
 * entity graphs, no lazy loading. Every query sees only <em>sellable</em> products ({@link #SELLABLE}) and the tr
 * texts; the one exception is {@link #findVariants}, which reports on variants that someone already holds.
 *
 * <p>Search (spec §5.1 "Arama"): the input is folded like the indexed text, {@code shop.immutable_unaccent(lower(q))}. A
 * product matches by Turkish full text ({@code search_vector @@ plainto_tsquery}) or by trigram word similarity of the
 * name ({@code <%}, typo tolerance), whose threshold is set for the current transaction only. The pg_trgm operators are
 * used unqualified: V8 puts the extension in a schema on the search path (public or Supabase's extensions), never in
 * shop.
 */
@Repository
public class StorefrontQueries {

    /** The only locale with content until Faz 8 (ADR-0007). */
    public static final String LOCALE = "tr";

    /**
     * {@code pg_trgm.word_similarity_threshold} for search. 0.3 is pg_trgm's default; StorefrontSearchTest pins
     * typo samples that must match and unrelated words that must not.
     */
    public static final String WORD_SIMILARITY_THRESHOLD = "0.3";

    /**
     * Spec §5.1 "Satılabilir ürün": the product is active, its category is active and it has an active variant. Needs
     * the aliases {@code p} (products) and {@code c} (its category). Written once; every storefront query uses it.
     */
    static final String SELLABLE = """
            p.is_active AND c.is_active
            AND EXISTS (SELECT 1 FROM shop.product_variants sv WHERE sv.product_id = p.id AND sv.is_active)""";

    /** A product with its tr texts and its category with tr texts. */
    private static final String VISIBLE_FROM = """
            FROM shop.products p
            JOIN shop.product_translations pt ON pt.product_id = p.id AND pt.locale = :locale
            JOIN shop.categories c ON c.id = p.category_id
            JOIN shop.category_translations ct ON ct.category_id = c.id AND ct.locale = :locale
            """;

    /** The normalised search input, once per statement. */
    private static final String SEARCH_INPUT = """
            CROSS JOIN (SELECT shop.immutable_unaccent(lower(:q)) AS qn,
                               plainto_tsquery('turkish', shop.immutable_unaccent(lower(:q))) AS tsq) s
            """;

    private static final String NAME_FOLDED = "shop.immutable_unaccent(lower(pt.name))";

    private static final String SEARCH_MATCH = "(pt.search_vector @@ s.tsq OR s.qn <% " + NAME_FOLDED + ")";

    private static final String COVER_COLUMNS = """
            cover.id AS cover_id, cover.storage_key AS cover_key, cover.alt_text AS cover_alt_text,
            cover.sort_order AS cover_sort_order
            """;

    private static final String COVER_LATERAL = """
            LEFT JOIN LATERAL (
                SELECT i.id, i.storage_key, i.alt_text, i.sort_order FROM shop.product_images i
                WHERE i.product_id = p.id ORDER BY i.sort_order LIMIT 1) cover ON true
            """;

    private static final String SUMMARY_COLUMNS = """
            SELECT p.id, pt.slug, pt.name, pt.short_description, p.product_type, ct.slug AS category_slug,
                   ct.name AS category_name, p.is_featured, pv.price AS price_from,
                   pv.compare_at_price AS compare_at_price_from, vs.variant_count, vs.any_in_stock,
                   CASE WHEN vs.variant_count = 1 THEN pv.id END AS single_variant_id,
            """ + COVER_COLUMNS;

    /** Cheapest active variant (ties: its position), active variant statistics, and the cover image. */
    private static final String SUMMARY_LATERALS = """
            CROSS JOIN LATERAL (
                SELECT v.id, v.price, v.compare_at_price FROM shop.product_variants v
                WHERE v.product_id = p.id AND v.is_active
                ORDER BY v.price, v.sort_order, v.created_at, v.id LIMIT 1) pv
            CROSS JOIN LATERAL (
                SELECT count(*) AS variant_count, coalesce(bool_or(v.stock_quantity > 0), false) AS any_in_stock
                FROM shop.product_variants v WHERE v.product_id = p.id AND v.is_active) vs
            """ + COVER_LATERAL;

    private final JdbcClient jdbc;

    StorefrontQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The id of an active category with this tr slug. */
    public Optional<UUID> findActiveCategoryId(String slug) {
        return jdbc.sql("""
                        SELECT c.id FROM shop.categories c
                        JOIN shop.category_translations ct ON ct.category_id = c.id AND ct.locale = :locale
                        WHERE ct.slug = :slug AND c.is_active
                        """)
                .param("locale", LOCALE)
                .param("slug", slug)
                .query(UUID.class)
                .optional();
    }

    /**
     * One page and the total: two statements, plus one to set the similarity threshold when searching. Needs a
     * transaction, because the threshold is transaction-local.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PageRows<ProductRow> findProducts(StorefrontCriteria criteria) {
        Map<String, Object> params = new HashMap<>();
        params.put("locale", LOCALE);
        String where = where(criteria, params);
        String from = VISIBLE_FROM + (criteria.q() == null ? "" : SEARCH_INPUT);
        if (criteria.q() != null) {
            params.put("q", criteria.q());
            jdbc.sql("SELECT set_config('pg_trgm.word_similarity_threshold', :threshold, true)")
                    .param("threshold", WORD_SIMILARITY_THRESHOLD)
                    .query(String.class)
                    .single();
        }
        params.put("limit", criteria.size());
        params.put("offset", criteria.offset());
        List<ProductRow> content = jdbc.sql(SUMMARY_COLUMNS + from + SUMMARY_LATERALS + where + "\nORDER BY "
                        + orderBy(criteria) + "\nLIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, row) -> productRow(rs))
                .list();
        long total = jdbc.sql("SELECT count(*)\n" + from + where)
                .params(params)
                .query(Long.class)
                .single();
        return new PageRows<>(content, total);
    }

    /** A sellable product by its tr slug, with the detail texts. */
    public Optional<ProductDetailRow> findProduct(String slug) {
        return jdbc.sql(SUMMARY_COLUMNS
                        + """
                        , pt.description, p.origin_region, p.harvest_year, pt.storage_info, pt.usage_warnings
                        """
                        + VISIBLE_FROM
                        + SUMMARY_LATERALS
                        + "WHERE " + SELLABLE + " AND pt.slug = :slug")
                .param("locale", LOCALE)
                .param("slug", slug)
                .query((rs, row) -> new ProductDetailRow(
                        productRow(rs),
                        rs.getString("description"),
                        rs.getString("origin_region"),
                        integer(rs, "harvest_year"),
                        rs.getString("storage_info"),
                        rs.getString("usage_warnings")))
                .optional();
    }

    /** The sellable ones among these products, in no particular order. At least one id. */
    public List<ProductRow> findProductsByIds(Collection<UUID> ids) {
        return jdbc.sql(SUMMARY_COLUMNS + VISIBLE_FROM + SUMMARY_LATERALS + "WHERE " + SELLABLE + " AND p.id IN (:ids)")
                .param("locale", LOCALE)
                .param("ids", ids)
                .query((rs, row) -> productRow(rs))
                .list();
    }

    public boolean existsSellableProduct(UUID id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 " + VISIBLE_FROM + "WHERE " + SELLABLE + " AND p.id = :id)")
                .param("locale", LOCALE)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    /** These variants with their products, also inactive ones, in no particular order. At least one id. */
    public List<VariantSnapshotRow> findVariants(Collection<UUID> ids) {
        return findVariantsWhere("v.id IN (:values)", ids);
    }

    /** Like {@link #findVariants}. At least one SKU. */
    public List<VariantSnapshotRow> findVariantsBySku(Collection<String> skus) {
        return findVariantsWhere("v.sku IN (:values)", skus);
    }

    private List<VariantSnapshotRow> findVariantsWhere(String condition, Collection<?> values) {
        return jdbc.sql("""
                        SELECT v.id, v.product_id, v.sku, p.product_type, pt.slug, pt.name, v.weight_grams, v.volume_ml,
                               v.packaging, p.origin_region, v.price, p.tax_rate, v.stock_quantity,
                               v.low_stock_threshold, v.is_active AND p.is_active AND c.is_active AS sellable,
                        """
                        + COVER_COLUMNS
                        + VISIBLE_FROM
                        + "JOIN shop.product_variants v ON v.product_id = p.id\n"
                        + COVER_LATERAL
                        + "WHERE "
                        + condition)
                .param("locale", LOCALE)
                .param("values", values)
                .query((rs, row) -> new VariantSnapshotRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("product_id", UUID.class),
                        rs.getString("sku"),
                        ProductType.valueOf(rs.getString("product_type")),
                        rs.getString("slug"),
                        rs.getString("name"),
                        cover(rs),
                        integer(rs, "weight_grams"),
                        integer(rs, "volume_ml"),
                        enumOrNull(Packaging.class, rs.getString("packaging")),
                        rs.getString("origin_region"),
                        rs.getBigDecimal("price"),
                        rs.getInt("tax_rate"),
                        rs.getInt("stock_quantity"),
                        rs.getInt("low_stock_threshold"),
                        rs.getBoolean("sellable")))
                .list();
    }

    /** Active variants in their admin-defined order. */
    public List<VariantRow> findActiveVariants(UUID productId) {
        return jdbc.sql("""
                        SELECT v.id, v.sku, v.weight_grams, v.volume_ml, v.packaging, v.price, v.compare_at_price,
                               v.stock_quantity, v.low_stock_threshold
                        FROM shop.product_variants v
                        WHERE v.product_id = :productId AND v.is_active
                        ORDER BY v.sort_order, v.created_at, v.id
                        """)
                .param("productId", productId)
                .query((rs, row) -> new VariantRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("sku"),
                        integer(rs, "weight_grams"),
                        integer(rs, "volume_ml"),
                        enumOrNull(Packaging.class, rs.getString("packaging")),
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("compare_at_price"),
                        rs.getInt("stock_quantity"),
                        rs.getInt("low_stock_threshold")))
                .list();
    }

    /** All images of a product, cover first. */
    public List<ImageRow> findImages(UUID productId) {
        return jdbc.sql("""
                        SELECT i.id, i.storage_key, i.alt_text, i.sort_order FROM shop.product_images i
                        WHERE i.product_id = :productId ORDER BY i.sort_order
                        """)
                .param("productId", productId)
                .query((rs, row) -> new ImageRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("storage_key"),
                        rs.getString("alt_text"),
                        rs.getInt("sort_order")))
                .list();
    }

    /** Active categories by sortOrder, each with its number of sellable products. */
    public List<CategoryRow> findActiveCategories() {
        return jdbc.sql("""
                        SELECT c.id, ct.slug, ct.name, ct.description,
                               (SELECT count(*) FROM shop.products p
                                JOIN shop.product_translations pt ON pt.product_id = p.id AND pt.locale = :locale
                                WHERE p.category_id = c.id AND %s) AS product_count
                        FROM shop.categories c
                        JOIN shop.category_translations ct ON ct.category_id = c.id AND ct.locale = :locale
                        WHERE c.is_active
                        ORDER BY c.sort_order, ct.name, c.id
                        """.formatted(SELLABLE))
                .param("locale", LOCALE)
                .query((rs, row) -> new CategoryRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("slug"),
                        rs.getString("name"),
                        rs.getString("description"),
                        rs.getLong("product_count")))
                .list();
    }

    /**
     * Filter values present among the sellable products of a category (null: all). The types are those of the whole
     * category, so that the panel can offer a second type; the other values are those of the products of the given
     * types (all types if empty). Weights and packagings come from active variants.
     */
    public FilterValuesRow findFilterValues(UUID categoryId, List<ProductType> types) {
        Map<String, Object> params = new HashMap<>();
        params.put("locale", LOCALE);
        String category = "";
        if (categoryId != null) {
            category = " AND p.category_id = :categoryId";
            params.put("categoryId", categoryId);
        }
        String selected = "true";
        if (!types.isEmpty()) {
            selected = "p.product_type IN (:types)";
            params.put("types", names(types));
        }
        String sql = """
                WITH base AS (
                    SELECT p.id, p.product_type, p.origin_region, p.harvest_year, %s AS selected
                    %s
                    WHERE %s%s
                )
                SELECT
                    ARRAY(SELECT DISTINCT b.product_type FROM base b) AS types,
                    ARRAY(SELECT DISTINCT v.weight_grams FROM base b
                          JOIN shop.product_variants v ON v.product_id = b.id AND v.is_active
                          WHERE b.selected AND v.weight_grams IS NOT NULL ORDER BY 1) AS weights,
                    ARRAY(SELECT DISTINCT v.packaging FROM base b
                          JOIN shop.product_variants v ON v.product_id = b.id AND v.is_active
                          WHERE b.selected AND v.packaging IS NOT NULL) AS packagings,
                    ARRAY(SELECT DISTINCT b.origin_region FROM base b
                          WHERE b.selected AND b.origin_region IS NOT NULL ORDER BY 1) AS origins,
                    ARRAY(SELECT DISTINCT b.harvest_year FROM base b
                          WHERE b.selected AND b.harvest_year IS NOT NULL ORDER BY 1) AS harvest_years
                """.formatted(selected, VISIBLE_FROM, SELLABLE, category);
        return jdbc.sql(sql)
                .params(params)
                .query((rs, row) -> new FilterValuesRow(
                        sortedEnums(StorefrontQueries.<ProductType>array(
                                rs, "types", value -> ProductType.valueOf((String) value))),
                        array(rs, "weights", value -> ((Number) value).intValue()),
                        sortedEnums(StorefrontQueries.<Packaging>array(
                                rs, "packagings", value -> Packaging.valueOf((String) value))),
                        array(rs, "origins", value -> (String) value),
                        array(rs, "harvest_years", value -> ((Number) value).intValue())))
                .single();
    }

    private static String where(StorefrontCriteria criteria, Map<String, Object> params) {
        StringBuilder where = new StringBuilder("WHERE ").append(SELLABLE);
        if (criteria.categoryId() != null) {
            where.append("\n  AND p.category_id = :categoryId");
            params.put("categoryId", criteria.categoryId());
        }
        if (!criteria.types().isEmpty()) {
            where.append("\n  AND p.product_type IN (:types)");
            params.put("types", names(criteria.types()));
        }
        if (!criteria.origins().isEmpty()) {
            where.append("\n  AND p.origin_region IN (:origins)");
            params.put("origins", criteria.origins());
        }
        if (!criteria.harvestYears().isEmpty()) {
            where.append("\n  AND p.harvest_year IN (:harvestYears)");
            params.put("harvestYears", criteria.harvestYears());
        }
        if (criteria.featuredOnly()) {
            where.append("\n  AND p.is_featured");
        }
        // Spec §5.1: weight and packaging are variant facts and must hold for the same active variant.
        if (!criteria.weights().isEmpty() || !criteria.packagings().isEmpty()) {
            where.append("\n  AND EXISTS (SELECT 1 FROM shop.product_variants fv")
                    .append(" WHERE fv.product_id = p.id AND fv.is_active");
            if (!criteria.weights().isEmpty()) {
                where.append(" AND fv.weight_grams IN (:weights)");
                params.put("weights", criteria.weights());
            }
            if (!criteria.packagings().isEmpty()) {
                where.append(" AND fv.packaging IN (:packagings)");
                params.put("packagings", names(criteria.packagings()));
            }
            where.append(")");
        }
        if (criteria.q() != null) {
            where.append("\n  AND ").append(SEARCH_MATCH);
        }
        return where.append('\n').toString();
    }

    private static String orderBy(StorefrontCriteria criteria) {
        return switch (criteria.sort()) {
            case featured -> "p.is_featured DESC, p.created_at DESC, p.id";
            case newest -> "p.created_at DESC, p.id";
            // Full-text hits first, by rank; then typo matches by how close the name is; id keeps pages stable.
            case relevance ->
                "(pt.search_vector @@ s.tsq) DESC, ts_rank(pt.search_vector, s.tsq) DESC, " + "word_similarity(s.qn, "
                        + NAME_FOLDED + ") DESC, p.id";
        };
    }

    private static ProductRow productRow(ResultSet rs) throws SQLException {
        return new ProductRow(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("name"),
                rs.getString("short_description"),
                ProductType.valueOf(rs.getString("product_type")),
                rs.getString("category_slug"),
                rs.getString("category_name"),
                rs.getBoolean("is_featured"),
                rs.getBigDecimal("price_from"),
                rs.getBigDecimal("compare_at_price_from"),
                rs.getLong("variant_count"),
                rs.getObject("single_variant_id", UUID.class),
                rs.getBoolean("any_in_stock"),
                cover(rs));
    }

    private static ImageRow cover(ResultSet rs) throws SQLException {
        UUID id = rs.getObject("cover_id", UUID.class);
        return id == null
                ? null
                : new ImageRow(
                        id, rs.getString("cover_key"), rs.getString("cover_alt_text"), rs.getInt("cover_sort_order"));
    }

    static Integer integer(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    static <E extends Enum<E>> E enumOrNull(Class<E> type, String name) {
        return name == null ? null : Enum.valueOf(type, name);
    }

    static List<String> names(List<? extends Enum<?>> values) {
        return values.stream().map(Enum::name).distinct().toList();
    }

    private static <T> List<T> array(ResultSet rs, String column, Function<Object, T> mapper) throws SQLException {
        Array array = rs.getArray(column);
        if (array == null) {
            return List.of();
        }
        try {
            return Arrays.stream((Object[]) array.getArray()).map(mapper).toList();
        } finally {
            array.free();
        }
    }

    private static <E extends Enum<E>> List<E> sortedEnums(List<E> values) {
        List<E> sorted = new ArrayList<>(values);
        sorted.sort(Comparator.naturalOrder());
        return List.copyOf(sorted);
    }
}
