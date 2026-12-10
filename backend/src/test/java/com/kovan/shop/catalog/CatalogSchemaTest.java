package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.Packaging;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductImage;
import com.kovan.shop.catalog.domain.ProductType;
import com.kovan.shop.catalog.domain.ProductVariant;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Migration V8 (spec F2 §3-§4): catalog tables, their constraints, and the search infrastructure. The database is
 * shared by the whole test run, so every row uses unique slugs, SKUs and storage keys.
 */
class CatalogSchemaTest extends IntegrationTest {

    private static final List<String> CATALOG_TABLES = List.of(
            "categories",
            "category_translations",
            "products",
            "product_translations",
            "product_variants",
            "product_images");

    /** Accent and case folding of search input and indexed names (spec §5.1). */
    private static final String MATCHES = """
            SELECT search_vector @@ plainto_tsquery('turkish', shop.immutable_unaccent(lower(:q)))
            FROM shop.product_translations WHERE product_id = :productId AND locale = 'tr'
            """;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void catalogTablesExistWithRowLevelSecurity() {
        // DatabaseBaselineTest checks RLS on every table in shop; this makes sure these tables are among them.
        Map<String, Boolean> rls =
                jdbc.sql("""
                        SELECT c.relname, c.relrowsecurity FROM pg_class c
                        JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relkind = 'r'
                        """).query((rs, i) -> Map.entry(rs.getString(1), rs.getBoolean(2))).list().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertThat(rls).containsKeys(CATALOG_TABLES.toArray(String[]::new));
        CATALOG_TABLES.forEach(table -> assertThat(rls.get(table)).as(table).isTrue());
    }

    @Test
    void searchIndexesExist() {
        Map<String, String> indexes =
                jdbc.sql("""
                        SELECT indexname, indexdef FROM pg_indexes
                        WHERE schemaname = 'shop' AND tablename = 'product_translations'
                        """).query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2))).list().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertThat(indexes.get("product_translations_search_vector_idx")).contains("USING gin (search_vector)");
        assertThat(indexes.get("product_translations_name_trgm_idx"))
                .contains("USING gin (shop.immutable_unaccent(lower((name)::text))")
                .contains("gin_trgm_ops");
        assertThat(jdbc.sql("""
                        SELECT attgenerated FROM pg_attribute
                        WHERE attrelid = 'shop.product_translations'::regclass AND attname = 'search_vector'
                        """).query(String.class).single()).isEqualTo("s");
    }

    // --- search infrastructure ---

    @Test
    void immutableUnaccentFoldsTurkishLettersAndIsImmutable() {
        assertThat(jdbc.sql("SELECT shop.immutable_unaccent('ışğüöç İŞĞÜÖÇ')")
                        .query(String.class)
                        .single())
                .isEqualTo("isguoc ISGUOC");
        // The search input is lower-cased before unaccent; under the database's collation lower('İ') is a plain 'i'.
        assertThat(jdbc.sql("SELECT shop.immutable_unaccent(lower('İSTANBUL ÇİÇEK'))")
                        .query(String.class)
                        .single())
                .isEqualTo("istanbul cicek");
        assertThat(jdbc.sql("SELECT provolatile FROM pg_proc WHERE oid = 'shop.immutable_unaccent(text)'::regprocedure")
                        .query(String.class)
                        .single())
                .isEqualTo("i");
    }

    @Test
    void fullTextSearchIgnoresAccentsAndCase() {
        UUID productId = insertProduct(insertCategory());
        insertTranslation(productId, "Çiçek Balı", "Yayla çiçeklerinden", "Ham, süzme bal.");

        assertThat(matches(productId, "cicek")).isTrue();
        assertThat(matches(productId, "ÇİÇEK")).isTrue();
        assertThat(matches(productId, "Çiçek balı")).isTrue();
        assertThat(matches(productId, "kestane")).isFalse();
    }

    @Test
    void searchVectorFollowsTheDescription() {
        UUID productId = insertProduct(insertCategory());
        insertTranslation(productId, "Çiçek Balı", null, "Ham bal.");
        assertThat(matches(productId, "propolis")).isFalse();

        jdbc.sql("""
                        UPDATE shop.product_translations SET description = 'Propolis katkılı.'
                        WHERE product_id = :productId
                        """).param("productId", productId).update();

        assertThat(matches(productId, "propolis")).isTrue();
    }

    @Test
    void searchVectorWeightsNameAboveDescription() {
        UUID productId = insertProduct(insertCategory());
        insertTranslation(productId, "Kestane Balı", "Karadeniz", "Polen");

        assertThat(matchesWeighted(productId, "kestane:A")).isTrue();
        assertThat(matchesWeighted(productId, "karadeniz:B")).isTrue();
        assertThat(matchesWeighted(productId, "polen:C")).isTrue();
        assertThat(matchesWeighted(productId, "polen:AB")).isFalse();
    }

    private boolean matchesWeighted(UUID productId, String tsquery) {
        return jdbc.sql("""
                        SELECT search_vector @@ to_tsquery('turkish', :q)
                        FROM shop.product_translations WHERE product_id = :productId
                        """)
                .param("q", tsquery)
                .param("productId", productId)
                .query(Boolean.class)
                .single();
    }

    /** "kestne": similarity stays low, word_similarity (the <% operator) is the one to use (spec §5.1, plan 2.1). */
    @Test
    void typoMatchesTheNameByWordSimilarity() {
        UUID productId = insertProduct(insertCategory());
        insertTranslation(productId, "Kestane Balı", null, null);

        Double score = jdbc.sql("""
                        SELECT word_similarity(shop.immutable_unaccent(lower(:q)), shop.immutable_unaccent(lower(name)))
                        FROM shop.product_translations WHERE product_id = :productId
                        """)
                .param("q", "kestne")
                .param("productId", productId)
                .query(Double.class)
                .single();
        assertThat(score).isGreaterThanOrEqualTo(0.3);
        assertThat(jdbc.sql("SELECT word_similarity('kestne', shop.immutable_unaccent(lower('Kestane Balı')))")
                        .query(Double.class)
                        .single())
                .isGreaterThanOrEqualTo(0.3);
    }

    // --- constraints ---

    @Test
    void variantPriceMustBePositive() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_price_ck",
                () -> insertVariant(productId, uniqueSku(), 250, null, null, "0.00", null, 1));
    }

    @Test
    void compareAtPriceMustBeAbovePrice() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_compare_at_price_ck",
                () -> insertVariant(productId, uniqueSku(), 250, null, null, "100.00", "100.00", 1));
        insertVariant(productId, uniqueSku(), 250, null, null, "100.00", "120.00", 1);
    }

    @Test
    void stockCannotBeNegative() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_stock_quantity_ck",
                () -> insertVariant(productId, uniqueSku(), 250, null, null, "10.00", null, -1));
    }

    @Test
    void variantNeedsWeightOrVolume() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_size_ck",
                () -> insertVariant(productId, uniqueSku(), null, null, "GLASS", "10.00", null, 1));
        insertVariant(productId, uniqueSku(), null, 30, "GLASS", "10.00", null, 1);
    }

    @Test
    void variantSizesMustBePositive() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_weight_grams_ck",
                () -> insertVariant(productId, uniqueSku(), 0, null, null, "10.00", null, 1));
        assertViolates(
                "product_variants_volume_ml_ck",
                () -> insertVariant(productId, uniqueSku(), null, -5, null, "10.00", null, 1));
    }

    @Test
    void unknownPackagingIsRejected() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_variants_packaging_ck",
                () -> insertVariant(productId, uniqueSku(), 250, null, "BOX", "10.00", null, 1));
    }

    @Test
    void skuIsUniqueAndUpperCase() {
        UUID productId = insertProduct(insertCategory());
        String sku = uniqueSku();
        insertVariant(productId, sku, 250, null, null, "10.00", null, 1);

        assertViolates(
                "product_variants_sku_uk", () -> insertVariant(productId, sku, 500, null, null, "10.00", null, 1));
        assertViolates(
                "product_variants_sku_ck",
                () -> insertVariant(productId, "bal-250", 1000, null, null, "10.00", null, 1));
    }

    @Test
    void productHasOneVariantPerSizeAndPackaging() {
        UUID productId = insertProduct(insertCategory());
        insertVariant(productId, uniqueSku(), 250, null, null, "10.00", null, 1);
        insertVariant(productId, uniqueSku(), 250, null, "GLASS", "10.00", null, 1);
        insertVariant(productId, uniqueSku(), 250, null, "TIN", "10.00", null, 1);

        // NULLS NOT DISTINCT: a second "250 g, no packaging" collides too.
        assertViolates(
                "product_variants_size_uk",
                () -> insertVariant(productId, uniqueSku(), 250, null, null, "12.00", null, 1));
        assertViolates(
                "product_variants_size_uk",
                () -> insertVariant(productId, uniqueSku(), 250, null, "GLASS", "12.00", null, 1));
        // The same size on another product is fine.
        insertVariant(insertProduct(insertCategory()), uniqueSku(), 250, null, null, "10.00", null, 1);
    }

    @Test
    void unknownTaxRateIsRejected() {
        UUID categoryId = insertCategory();
        assertViolates("products_tax_rate_ck", () -> insertProduct(categoryId, "HONEY", 18, null));
    }

    @Test
    void unknownProductTypeIsRejected() {
        UUID categoryId = insertCategory();
        assertViolates("products_product_type_ck", () -> insertProduct(categoryId, "WAX", 1, null));
    }

    @Test
    void harvestYearMustBePlausible() {
        UUID categoryId = insertCategory();
        assertViolates("products_harvest_year_ck", () -> insertProduct(categoryId, "HONEY", 1, 1899));
        insertProduct(categoryId, "HONEY", 1, 2025);
    }

    @Test
    void slugMustBeLowerCaseWordsJoinedByHyphens() {
        UUID productId = insertProduct(insertCategory());
        for (String slug : List.of("Cicek-Bali", "cicek--bali", "-cicek", "cicek-", "çiçek-balı", "cicek bali")) {
            assertViolates(
                    "product_translations_slug_ck",
                    () -> insertTranslation(productId, "tr", slug, "Çiçek Balı", null, null));
        }
        assertViolates(
                "category_translations_slug_ck", () -> insertCategoryTranslation(insertCategory(), "tr", "Bal", "Bal"));
    }

    @Test
    void localeIsTwoLowerCaseLetters() {
        UUID productId = insertProduct(insertCategory());
        assertViolates(
                "product_translations_locale_ck",
                () -> insertTranslation(productId, "TR", uniqueSlug(), "Bal", null, null));
    }

    @Test
    void slugIsUniquePerLocale() {
        String slug = uniqueSlug();
        insertTranslation(insertProduct(insertCategory()), "tr", slug, "Çiçek Balı", null, null);
        assertViolates(
                "product_translations_locale_slug_uk",
                () -> insertTranslation(insertProduct(insertCategory()), "tr", slug, "Başka Bal", null, null));
        // Another locale may use the same slug.
        insertTranslation(insertProduct(insertCategory()), "en", slug, "Flower Honey", null, null);

        String categorySlug = uniqueSlug();
        insertCategoryTranslation(insertCategory(), "tr", categorySlug, "Bal");
        assertViolates(
                "category_translations_locale_slug_uk",
                () -> insertCategoryTranslation(insertCategory(), "tr", categorySlug, "Bal"));
    }

    @Test
    void productHasAtMostEightImagePositions() {
        UUID productId = insertProduct(insertCategory());
        insertImage(productId, 7);
        assertViolates("product_images_sort_order_ck", () -> insertImage(productId, 8));
    }

    @Test
    void imagePositionIsUniquePerProduct() {
        UUID productId = insertProduct(insertCategory());
        insertImage(productId, 0);
        // Deferred: outside an explicit transaction the statement's own commit fails.
        assertViolates("product_images_product_id_sort_order_uk", () -> insertImage(productId, 0));
    }

    @Test
    void categoryWithProductsCannotBeDeleted() {
        UUID categoryId = insertCategory();
        insertProduct(categoryId);

        assertViolates(
                "products_category_fk",
                () -> jdbc.sql("DELETE FROM shop.categories WHERE id = :id")
                        .param("id", categoryId)
                        .update());

        UUID emptyCategoryId = insertCategory();
        insertCategoryTranslation(emptyCategoryId, "tr", uniqueSlug(), "Boş");
        assertThat(jdbc.sql("DELETE FROM shop.categories WHERE id = :id")
                        .param("id", emptyCategoryId)
                        .update())
                .isOne();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.category_translations WHERE category_id = :id")
                        .param("id", emptyCategoryId)
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    // --- JPA mapping ---

    @Test
    void imagePositionsSwapInsideOneTransaction() {
        UUID productId = insertProduct(insertCategory());
        UUID first = insertImage(productId, 0);
        UUID second = insertImage(productId, 1);

        transaction.executeWithoutResult(status -> {
            entityManager.find(ProductImage.class, first).moveTo(1);
            entityManager.find(ProductImage.class, second).moveTo(0);
            entityManager.flush();
        });

        assertThat(jdbc.sql("SELECT id FROM shop.product_images WHERE product_id = :productId ORDER BY sort_order")
                        .param("productId", productId)
                        .query(UUID.class)
                        .list())
                .containsExactly(second, first);

        // Two images left on the same position still fail, at commit.
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    entityManager.find(ProductImage.class, first).moveTo(0);
                    entityManager.flush();
                }))
                .rootCause()
                .hasMessageContaining("product_images_product_id_sort_order_uk");
    }

    @Test
    void productRoundTripsThroughJpaWithVariantsImagesAndTranslations() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String productSlug = uniqueSlug();
        String sku = uniqueSku();

        UUID productId = transaction.execute(status -> {
            Category category = new Category(1, true, now);
            category.translate("tr", uniqueSlug(), "Bal", "Ham bal çeşitleri", now);
            entityManager.persist(category);

            Product product = new Product(category, ProductType.HONEY, "Karadeniz", 2025, 1, true, now);
            product.translate(
                    "tr",
                    productSlug,
                    "Kestane Balı",
                    "Koyu ve hafif acı",
                    "**Ham** kestane balı.",
                    "Bir yaşından küçük bebeklere verilmez.",
                    "Serin ve kuru yerde saklayın.",
                    now);
            product.addVariant(sku + "-250", 250, null, Packaging.GLASS, new BigDecimal("349.90"), null, 10, 5, 0, now);
            product.addVariant(
                    sku + "-500",
                    500,
                    null,
                    Packaging.GLASS,
                    new BigDecimal("599.90"),
                    new BigDecimal("649.90"),
                    3,
                    5,
                    1,
                    now);
            product.addVariant(sku + "-1000", 1000, null, Packaging.TIN, new BigDecimal("999.00"), null, 0, 5, 2, now);
            product.addImage("products/" + UUID.randomUUID() + ".webp", "Kavanoz", 1, now);
            product.addImage("products/" + UUID.randomUUID() + ".webp", "Kapak", 0, now);
            entityManager.persist(product);
            return product.getId();
        });

        transaction.executeWithoutResult(status -> {
            entityManager.clear();
            Product product = entityManager.find(Product.class, productId);
            assertThat(product.getVersion()).isZero();
            assertThat(product.isActive()).isFalse();
            assertThat(product.isFeatured()).isTrue();
            assertThat(product.getProductType()).isEqualTo(ProductType.HONEY);
            assertThat(product.getHarvestYear()).isEqualTo(2025);
            assertThat(product.getTaxRate()).isEqualTo(1);
            assertThat(product.getCreatedAt()).isEqualTo(now);
            assertThat(product.getCategory().translation("tr").orElseThrow().getName())
                    .isEqualTo("Bal");
            assertThat(product.translation("tr").orElseThrow().getSlug()).isEqualTo(productSlug);
            assertThat(product.translation("tr").orElseThrow().getUsageWarnings())
                    .isEqualTo("Bir yaşından küçük bebeklere verilmez.");
            assertThat(product.getVariants())
                    .extracting(ProductVariant::getSku)
                    .containsExactly(sku + "-250", sku + "-500", sku + "-1000");
            assertThat(product.getVariants().get(0).getPrice()).isEqualByComparingTo("349.90");
            assertThat(product.getVariants().get(1).getCompareAtPrice()).isEqualTo(new BigDecimal("649.90"));
            assertThat(product.getVariants().get(2).getPackaging()).isEqualTo(Packaging.TIN);
            assertThat(product.getVariants().get(2).getVolumeMl()).isNull();
            assertThat(product.getImages()).extracting(ProductImage::getAltText).containsExactly("Kapak", "Kavanoz");

            product.activate(now.plusSeconds(1));
            product.getVariants().get(0).changeStock(40, now.plusSeconds(1));
        });

        transaction.executeWithoutResult(status -> {
            entityManager.clear();
            Product product = entityManager.find(Product.class, productId);
            assertThat(product.isActive()).isTrue();
            assertThat(product.getVersion()).isOne();
            ProductVariant variant = product.getVariants().get(0);
            assertThat(variant.getStockQuantity()).isEqualTo(40);
            assertThat(variant.getVersion()).isOne();
            assertThat(product.getVariants().get(1).getVersion()).isZero();
        });

        // The generated column is filled for rows written through JPA too.
        assertThat(matches(productId, "kestane")).isTrue();
    }

    // --- helpers ---

    private boolean matches(UUID productId, String query) {
        return jdbc.sql(MATCHES)
                .param("q", query)
                .param("productId", productId)
                .query(Boolean.class)
                .single();
    }

    private static void assertViolates(String constraint, Executable insert) {
        assertThatThrownBy(insert::execute)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private UUID insertCategory() {
        return jdbc.sql("""
                        INSERT INTO shop.categories (sort_order, is_active, created_at, updated_at)
                        VALUES (0, true, now(), now())
                        RETURNING id
                        """).query(UUID.class).single();
    }

    private void insertCategoryTranslation(UUID categoryId, String locale, String slug, String name) {
        jdbc.sql("""
                        INSERT INTO shop.category_translations (category_id, locale, slug, name)
                        VALUES (:categoryId, :locale, :slug, :name)
                        """)
                .param("categoryId", categoryId)
                .param("locale", locale)
                .param("slug", slug)
                .param("name", name)
                .update();
    }

    private UUID insertProduct(UUID categoryId) {
        return insertProduct(categoryId, "HONEY", 1, null);
    }

    private UUID insertProduct(UUID categoryId, String type, int taxRate, Integer harvestYear) {
        return jdbc.sql("""
                        INSERT INTO shop.products (category_id, product_type, harvest_year, tax_rate, created_at,
                                                   updated_at)
                        VALUES (:categoryId, :type, :harvestYear, :taxRate, now(), now())
                        RETURNING id
                        """)
                .param("categoryId", categoryId)
                .param("type", type)
                .param("harvestYear", harvestYear, Types.SMALLINT)
                .param("taxRate", taxRate)
                .query(UUID.class)
                .single();
    }

    private void insertTranslation(UUID productId, String name, String shortDescription, String description) {
        jdbc.sql("""
                        INSERT INTO shop.product_translations (product_id, locale, slug, name, short_description,
                                                               description)
                        VALUES (:productId, 'tr', :slug, :name, :shortDescription, :description)
                        """)
                .param("productId", productId)
                .param("slug", uniqueSlug())
                .param("name", name)
                .param("shortDescription", shortDescription, Types.VARCHAR)
                .param("description", description, Types.VARCHAR)
                .update();
    }

    private void insertTranslation(
            UUID productId, String locale, String slug, String name, String shortDescription, String description) {
        jdbc.sql("""
                        INSERT INTO shop.product_translations (product_id, locale, slug, name, short_description,
                                                               description)
                        VALUES (:productId, :locale, :slug, :name, :shortDescription, :description)
                        """)
                .param("productId", productId)
                .param("locale", locale)
                .param("slug", slug)
                .param("name", name)
                .param("shortDescription", shortDescription, Types.VARCHAR)
                .param("description", description, Types.VARCHAR)
                .update();
    }

    private void insertVariant(
            UUID productId,
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            String packaging,
            String price,
            String compareAtPrice,
            int stock) {
        jdbc.sql("""
                        INSERT INTO shop.product_variants (product_id, sku, weight_grams, volume_ml, packaging, price,
                                                           compare_at_price, stock_quantity, created_at, updated_at)
                        VALUES (:productId, :sku, :weightGrams, :volumeMl, :packaging, :price, :compareAtPrice, :stock,
                                now(), now())
                        """)
                .param("productId", productId)
                .param("sku", sku)
                .param("weightGrams", weightGrams, Types.INTEGER)
                .param("volumeMl", volumeMl, Types.INTEGER)
                .param("packaging", packaging, Types.VARCHAR)
                .param("price", new BigDecimal(price))
                .param("compareAtPrice", compareAtPrice == null ? null : new BigDecimal(compareAtPrice), Types.NUMERIC)
                .param("stock", stock)
                .update();
    }

    private UUID insertImage(UUID productId, int sortOrder) {
        return jdbc.sql("""
                        INSERT INTO shop.product_images (product_id, storage_key, sort_order, created_at)
                        VALUES (:productId, :key, :sortOrder, now())
                        RETURNING id
                        """)
                .param("productId", productId)
                .param("key", "products/" + productId + "/" + UUID.randomUUID() + ".jpg")
                .param("sortOrder", sortOrder, Types.SMALLINT)
                .query(UUID.class)
                .single();
    }

    private static String uniqueSlug() {
        return "urun-" + UUID.randomUUID();
    }

    private static String uniqueSku() {
        return "SKU-" + UUID.randomUUID().toString().toUpperCase();
    }
}
