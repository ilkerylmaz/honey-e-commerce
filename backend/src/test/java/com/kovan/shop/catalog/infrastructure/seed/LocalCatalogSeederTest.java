package com.kovan.shop.catalog.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.IntegrationTest;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.application.image.ImageType;
import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductImageRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.ProductVariantRepository;
import com.kovan.shop.catalog.infrastructure.seed.LocalCatalogSeeder.Result;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedCategory;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedProduct;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.storage.FileStorageException;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The local catalog seed (spec F2 §12): what it creates, that a second run creates nothing, that a hand-made catalog
 * is left alone, and that the storefront shows the seeded states. The test context does not turn the seed on, so each
 * test builds the seeder itself. The database is shared by the whole run: seeded rows, and the rows a test puts in
 * their way, are removed before and after each test.
 */
class LocalCatalogSeederTest extends IntegrationTest {

    private static final Set<String> CATEGORY_SLUGS =
            SeedCatalog.CATEGORIES.stream().map(SeedCategory::slug).collect(Collectors.toSet());

    private static final List<String> PRODUCT_SLUGS =
            SeedCatalog.PRODUCTS.stream().map(SeedProduct::slug).toList();

    private static final int VARIANT_COUNT = SeedCatalog.PRODUCTS.stream()
            .mapToInt(product -> product.variants().size())
            .sum();

    private static final int IMAGE_COUNT = SeedCatalog.PRODUCTS.stream()
            .mapToInt(product -> SeedImages.of(product).size())
            .sum();

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductVariantRepository variants;

    @Autowired
    private ProductImageRepository images;

    @Autowired
    private InMemoryFileStorage storage;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private ApplicationContext context;

    private LocalCatalogSeeder seeder;

    @BeforeEach
    void prepare() {
        removeSeedData();
        rateLimiter.reset();
        seeder = new LocalCatalogSeeder(categories, products, variants, images, storage, transactionManager, clock);
    }

    @AfterEach
    void cleanUp() {
        removeSeedData();
    }

    @Test
    void isOffUnlessTurnedOn() {
        assertThat(context.getBeanProvider(LocalCatalogSeeder.class).getIfAvailable())
                .isNull();
        assertThat(context.getEnvironment().getProperty(LocalCatalogSeeder.PROPERTY, Boolean.class))
                .isFalse();
    }

    @Test
    void seedsTheCatalogAndASecondRunCreatesNothing() {
        Result first = seeder.seed();

        assertThat(first).isEqualTo(new Result(3, 0, PRODUCT_SLUGS.size(), 0, 0, IMAGE_COUNT));
        assertThat(PRODUCT_SLUGS).hasSize(13);
        assertThat(seededCounts()).isEqualTo(List.of(3L, 13L, (long) VARIANT_COUNT, (long) IMAGE_COUNT));

        Result second = seeder.seed();

        assertThat(second).isEqualTo(new Result(0, 3, 0, PRODUCT_SLUGS.size(), 0, 0));
        assertThat(seededCounts()).isEqualTo(List.of(3L, 13L, (long) VARIANT_COUNT, (long) IMAGE_COUNT));
    }

    @Test
    void aFailedProductLeavesNoRowsAndTheNextRunCreatesIt() {
        storage.failWith(new FileStorageException("storage down"));
        Result failed;
        try {
            failed = seeder.seed();
        } finally {
            storage.recover();
        }

        // Each product is its own transaction: the image failure rolled back its rows, the run went on.
        assertThat(failed).isEqualTo(new Result(3, 0, 0, 0, PRODUCT_SLUGS.size(), 0));
        assertThat(seededCounts()).isEqualTo(List.of(3L, 0L, 0L, 0L));

        Result retried = seeder.seed();

        assertThat(retried).isEqualTo(new Result(0, 3, PRODUCT_SLUGS.size(), 0, 0, IMAGE_COUNT));
        assertThat(seededCounts()).isEqualTo(List.of(3L, 13L, (long) VARIANT_COUNT, (long) IMAGE_COUNT));
    }

    @Test
    void storesEveryImageAsAPngUnderARandomKey() {
        seeder.seed();

        List<Map<String, Object>> rows =
                jdbc.sql("""
                        SELECT i.product_id, i.storage_key, i.sort_order, i.alt_text
                        FROM shop.product_images i
                        JOIN shop.product_translations t ON t.product_id = i.product_id AND t.locale = 'tr'
                        WHERE t.slug IN (:slugs)
                        ORDER BY i.product_id, i.sort_order
                        """).param("slugs", PRODUCT_SLUGS).query().listOfRows();
        assertThat(rows).hasSize(IMAGE_COUNT);
        for (Map<String, Object> row : rows) {
            String key = (String) row.get("storage_key");
            InMemoryFileStorage.StoredFile file = storage.get(key).orElseThrow();
            ImageType type = ImageType.detect(Arrays.copyOf(file.bytes(), ImageType.HEADER_LENGTH))
                    .orElseThrow();
            assertThat(key).matches("products/" + row.get("product_id") + "/[0-9a-f-]{36}\\." + type.extension());
            assertThat(file.contentType()).isEqualTo(type.mediaType());
            assertThat((String) row.get("alt_text")).isNotBlank();
        }
        // Dense positions from 0 (the cover) in every product.
        Map<Object, List<Integer>> positions = rows.stream()
                .collect(Collectors.groupingBy(
                        row -> row.get("product_id"),
                        Collectors.mapping(row -> ((Number) row.get("sort_order")).intValue(), Collectors.toList())));
        positions
                .values()
                .forEach(list -> assertThat(list)
                        .isEqualTo(IntStream.range(0, list.size()).boxed().toList()));
    }

    @Test
    void leavesAHandMadeCatalogAlone() {
        UUID category = insertCategory("bal", "Ballarımız", false, 7);
        UUID sameSlug = insertProduct(category, "kestane-bali", "Elle Girilen Kestane", "MANUAL-" + suffix());
        UUID sameSku = insertProduct(category, "elle-cam-bali", "Elle Girilen Çam", "SEED-CAM-450G-GLASS");
        Map<String, Object> categoryBefore = categoryRow(category);
        List<Map<String, Object>> productsBefore = List.of(productRows(sameSlug), productRows(sameSku));

        Result result = seeder.seed();

        assertThat(result)
                .isEqualTo(new Result(
                        2, 1, PRODUCT_SLUGS.size() - 2, 2, 0, IMAGE_COUNT - imagesOf("kestane-bali", "cam-bali")));
        assertThat(categoryRow(category)).isEqualTo(categoryBefore);
        assertThat(List.of(productRows(sameSlug), productRows(sameSku))).isEqualTo(productsBefore);
        // The honeys went into the existing category; the skipped ones were not created under another slug.
        assertThat(jdbc.sql("""
                        SELECT p.category_id FROM shop.products p
                        JOIN shop.product_translations t ON t.product_id = p.id AND t.locale = 'tr'
                        WHERE t.slug = 'cicek-bali'
                        """).query(UUID.class).single()).isEqualTo(category);
        assertThat(jdbc.sql("SELECT count(*) FROM shop.product_translations WHERE locale = 'tr' AND slug = 'cam-bali'")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.product_variants WHERE sku LIKE 'SEED-KESTANE-%'")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM shop.category_translations WHERE locale = 'tr' AND slug = 'bal'")
                        .query(Long.class)
                        .single())
                .isOne();

        Result again = seeder.seed();

        assertThat(again).isEqualTo(new Result(0, 3, 0, PRODUCT_SLUGS.size(), 0, 0));
        assertThat(categoryRow(category)).isEqualTo(categoryBefore);
    }

    @Test
    void coversTheStorefrontStates() {
        seeder.seed();

        Map<String, Object> facts = jdbc.sql("""
                        SELECT
                          count(*) FILTER (WHERE v.stock_quantity = 0) AS sold_out,
                          count(*) FILTER (WHERE v.stock_quantity > 0 AND v.stock_quantity <= v.low_stock_threshold)
                            AS low,
                          count(*) FILTER (WHERE v.compare_at_price > v.price) AS discounted,
                          count(*) FILTER (WHERE v.weight_grams IS NULL AND v.volume_ml IS NOT NULL) AS volume_only,
                          count(DISTINCT v.packaging) AS packagings,
                          count(DISTINCT p.id) FILTER (WHERE NOT p.is_active) AS inactive,
                          count(DISTINCT p.id) FILTER (WHERE p.is_featured AND p.is_active) AS featured,
                          count(DISTINCT p.origin_region) AS origins,
                          count(DISTINCT p.harvest_year) AS harvest_years,
                          count(DISTINCT p.product_type) AS types,
                          count(*) FILTER (WHERE p.tax_rate <> 1) AS other_tax_rates
                        FROM shop.product_variants v
                        JOIN shop.products p ON p.id = v.product_id
                        WHERE v.sku LIKE 'SEED-%'
                        """).query().singleRow();
        assertThat(count(facts, "sold_out")).isPositive();
        assertThat(count(facts, "low")).isPositive();
        assertThat(count(facts, "discounted")).isPositive();
        assertThat(count(facts, "volume_only")).isPositive();
        assertThat(count(facts, "packagings")).isEqualTo(Packaging.values().length);
        assertThat(count(facts, "inactive")).isOne();
        assertThat(count(facts, "featured")).isGreaterThanOrEqualTo(3);
        assertThat(count(facts, "origins")).isGreaterThanOrEqualTo(3);
        assertThat(count(facts, "harvest_years")).isGreaterThanOrEqualTo(2);
        assertThat(count(facts, "types")).isEqualTo(3);
        assertThat(count(facts, "other_tax_rates")).isZero();

        // Through the storefront: typo and accent search, stock states, the inactive product.
        assertThat(names("/api/v1/products?category=bal&q=kestne")).contains("Kestane Balı");
        assertThat(names("/api/v1/products?category=bal&q=cicek")).contains("Çiçek Balı");
        assertThat(names("/api/v1/products?category=bal")).doesNotContain("Narenciye Balı");
        assertThat(status("/api/v1/products/narenciye-bali")).isEqualTo(404);

        JsonNode honeys = getOk("/api/v1/products?category=bal&size=48").path("content");
        assertThat(stockStatusOf(honeys, "yayla-bali")).isEqualTo("OUT_OF_STOCK");
        assertThat(stockStatusOf(honeys, "kestane-bali")).isEqualTo("IN_STOCK");

        JsonNode drop = getOk("/api/v1/products/propolis-damla");
        assertThat(drop.path("variants")
                        .valueStream()
                        .map(variant -> variant.path("volumeMl").asInt()
                                + ":" + !variant.hasNonNull("weightGrams")
                                + ":" + variant.path("stockStatus").asString())
                        .toList())
                .containsExactly("20:true:IN_STOCK", "50:true:LOW_STOCK");
        assertThat(drop.path("images")).hasSize(imagesOf("propolis-damla"));
        assertThat(drop.path("usageWarnings").asString()).isNotBlank();

        JsonNode filters = getOk("/api/v1/products/filters?category=bal");
        assertThat(filters.path("origins").valueStream().map(JsonNode::asString).toList())
                .contains("Zonguldak", "Ardahan", "Muğla")
                .doesNotContain("Hatay");
    }

    // --- helpers ---

    private List<Long> seededCounts() {
        return List.of(
                jdbc.sql("SELECT count(*) FROM shop.category_translations WHERE locale = 'tr' AND slug IN (:slugs)")
                        .param("slugs", CATEGORY_SLUGS)
                        .query(Long.class)
                        .single(),
                jdbc.sql("SELECT count(*) FROM shop.product_translations WHERE locale = 'tr' AND slug IN (:slugs)")
                        .param("slugs", PRODUCT_SLUGS)
                        .query(Long.class)
                        .single(),
                jdbc.sql("SELECT count(*) FROM shop.product_variants WHERE sku LIKE 'SEED-%'")
                        .query(Long.class)
                        .single(),
                jdbc.sql("""
                                SELECT count(*) FROM shop.product_images i
                                JOIN shop.product_translations t ON t.product_id = i.product_id AND t.locale = 'tr'
                                WHERE t.slug IN (:slugs)
                                """).param("slugs", PRODUCT_SLUGS).query(Long.class).single());
    }

    private static int imagesOf(String... slugs) {
        Set<String> wanted = Set.of(slugs);
        return SeedCatalog.PRODUCTS.stream()
                .filter(product -> wanted.contains(product.slug()))
                .mapToInt(product -> SeedImages.of(product).size())
                .sum();
    }

    private static long count(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().toUpperCase();
    }

    private UUID insertCategory(String slug, String name, boolean active, int sortOrder) {
        UUID id = jdbc.sql("""
                        INSERT INTO shop.categories (sort_order, is_active, created_at, updated_at)
                        VALUES (:sortOrder, :active, '2026-01-02T03:04:05Z', '2026-01-02T03:04:05Z') RETURNING id
                        """)
                .param("sortOrder", sortOrder)
                .param("active", active)
                .query(UUID.class)
                .single();
        jdbc.sql("""
                        INSERT INTO shop.category_translations (category_id, locale, slug, name, description)
                        VALUES (:id, 'tr', :slug, :name, 'Elle girildi')
                        """).param("id", id).param("slug", slug).param("name", name).update();
        return id;
    }

    private UUID insertProduct(UUID categoryId, String slug, String name, String sku) {
        UUID id =
                jdbc.sql("""
                        INSERT INTO shop.products (category_id, product_type, tax_rate, is_active, is_featured,
                                                   created_at, updated_at)
                        VALUES (:categoryId, 'HONEY', 1, true, false, '2026-01-02T03:04:05Z', '2026-01-02T03:04:05Z')
                        RETURNING id
                        """).param("categoryId", categoryId).query(UUID.class).single();
        jdbc.sql("""
                        INSERT INTO shop.product_translations (product_id, locale, slug, name)
                        VALUES (:id, 'tr', :slug, :name)
                        """).param("id", id).param("slug", slug).param("name", name).update();
        jdbc.sql("""
                        INSERT INTO shop.product_variants (product_id, sku, weight_grams, price, stock_quantity,
                                                           created_at, updated_at)
                        VALUES (:id, :sku, 450, 100.00, 10, '2026-01-02T03:04:05Z', '2026-01-02T03:04:05Z')
                        """).param("id", id).param("sku", sku).update();
        return id;
    }

    private Map<String, Object> categoryRow(UUID id) {
        return jdbc.sql("""
                        SELECT c.sort_order, c.is_active, c.created_at, c.updated_at, c.version, t.slug, t.name,
                               t.description
                        FROM shop.categories c JOIN shop.category_translations t ON t.category_id = c.id
                        WHERE c.id = :id
                        """).param("id", id).query().singleRow();
    }

    /** The product, its translations and variants, and how many images it has. */
    private Map<String, Object> productRows(UUID id) {
        return Map.of(
                "product",
                jdbc.sql("""
                                SELECT category_id, product_type, is_active, is_featured, updated_at, version
                                FROM shop.products WHERE id = :id
                                """).param("id", id).query().singleRow(),
                "translations",
                jdbc.sql("SELECT locale, slug, name FROM shop.product_translations WHERE product_id = :id")
                        .param("id", id)
                        .query()
                        .listOfRows(),
                "variants",
                jdbc.sql("""
                                SELECT sku, weight_grams, price, stock_quantity, updated_at, version
                                FROM shop.product_variants WHERE product_id = :id ORDER BY sku
                                """).param("id", id).query().listOfRows(),
                "images",
                jdbc.sql("SELECT count(*) FROM shop.product_images WHERE product_id = :id")
                        .param("id", id)
                        .query(Long.class)
                        .single());
    }

    /**
     * Removes the seeded products and those that stand in their way (seed slug or SKU), then the seed's categories
     * once they are empty. Other tests never use these slugs or the SEED- prefix.
     */
    private void removeSeedData() {
        List<UUID> ids =
                jdbc.sql("""
                        SELECT product_id FROM shop.product_translations WHERE locale = 'tr' AND slug IN (:slugs)
                        UNION
                        SELECT product_id FROM shop.product_variants WHERE sku LIKE 'SEED-%'
                        """).param("slugs", PRODUCT_SLUGS).query(UUID.class).list();
        if (!ids.isEmpty()) {
            for (String table : List.of("product_images", "product_variants")) {
                jdbc.sql("DELETE FROM shop." + table + " WHERE product_id IN (:ids)")
                        .param("ids", ids)
                        .update();
            }
            jdbc.sql("DELETE FROM shop.products WHERE id IN (:ids)")
                    .param("ids", ids)
                    .update();
        }
        jdbc.sql("""
                        DELETE FROM shop.categories c
                        WHERE c.id IN (SELECT category_id FROM shop.category_translations
                                       WHERE locale = 'tr' AND slug IN (:slugs))
                          AND NOT EXISTS (SELECT 1 FROM shop.products p WHERE p.category_id = c.id)
                        """).param("slugs", CATEGORY_SLUGS).update();
    }

    private int status(String uri) {
        return mvc.get().uri(uri).exchange().getResponse().getStatus();
    }

    private JsonNode getOk(String uri) {
        MvcTestResult result = mvc.get().uri(uri).exchange();
        assertThat(result).hasStatusOk();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private List<String> names(String uri) {
        return getOk(uri)
                .path("content")
                .valueStream()
                .map(item -> item.path("name").asString())
                .toList();
    }

    private static String stockStatusOf(JsonNode items, String slug) {
        return items.valueStream()
                .filter(item -> item.path("slug").asString().equals(slug))
                .findFirst()
                .orElseThrow()
                .path("stockStatus")
                .asString();
    }
}
