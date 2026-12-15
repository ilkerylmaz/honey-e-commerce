package com.kovan.shop.catalog;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Catalog rows written straight to the database, for storefront tests that need exact creation times, inactive rows or
 * many products quickly. The database is shared by the whole test run, so every slug and SKU is unique; tests narrow
 * their lists with their own category.
 */
public final class CatalogFixtures {

    private final JdbcClient jdbc;

    public CatalogFixtures(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record CategoryRow(UUID id, String slug) {}

    public record ProductRow(UUID id, String slug, List<UUID> variantIds) {}

    public static String uniqueSlug(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    public static String uniqueSku() {
        return "T-" + UUID.randomUUID().toString().toUpperCase();
    }

    public CategoryRow category() {
        return category(true, 0, "Kategori");
    }

    public CategoryRow category(boolean active, int sortOrder, String name) {
        UUID id = jdbc.sql("""
                        INSERT INTO shop.categories (sort_order, is_active, created_at, updated_at)
                        VALUES (:sortOrder, :active, now(), now()) RETURNING id
                        """)
                .param("sortOrder", sortOrder)
                .param("active", active)
                .query(UUID.class)
                .single();
        String slug = uniqueSlug("kat");
        jdbc.sql("""
                        INSERT INTO shop.category_translations (category_id, locale, slug, name, description)
                        VALUES (:id, 'tr', :slug, :name, 'Açıklama')
                        """).param("id", id).param("slug", slug).param("name", name).update();
        return new CategoryRow(id, slug);
    }

    public void setCategoryActive(UUID categoryId, boolean active) {
        jdbc.sql("UPDATE shop.categories SET is_active = :active WHERE id = :id")
                .param("active", active)
                .param("id", categoryId)
                .update();
    }

    public ProductBuilder product(UUID categoryId) {
        return new ProductBuilder(categoryId);
    }

    public record Variant(
            Integer weightGrams,
            Integer volumeMl,
            String packaging,
            String price,
            String compareAtPrice,
            int stock,
            int threshold,
            boolean active,
            int sortOrder) {}

    public final class ProductBuilder {

        private final UUID categoryId;
        private String name = "Ürün";
        private String shortDescription;
        private String description;
        private String type = "HONEY";
        private String origin;
        private Integer harvestYear;
        private boolean featured;
        private boolean active = true;
        private Instant createdAt = Instant.now();
        private int images;
        private final List<Variant> variants = new ArrayList<>();

        private ProductBuilder(UUID categoryId) {
            this.categoryId = categoryId;
        }

        public ProductBuilder name(String value) {
            this.name = value;
            return this;
        }

        public ProductBuilder texts(String shortDescriptionValue, String descriptionValue) {
            this.shortDescription = shortDescriptionValue;
            this.description = descriptionValue;
            return this;
        }

        public ProductBuilder type(String value) {
            this.type = value;
            return this;
        }

        public ProductBuilder origin(String value) {
            this.origin = value;
            return this;
        }

        public ProductBuilder harvestYear(Integer value) {
            this.harvestYear = value;
            return this;
        }

        public ProductBuilder featured(boolean value) {
            this.featured = value;
            return this;
        }

        public ProductBuilder active(boolean value) {
            this.active = value;
            return this;
        }

        public ProductBuilder createdAt(Instant value) {
            this.createdAt = value;
            return this;
        }

        public ProductBuilder images(int count) {
            this.images = count;
            return this;
        }

        /** An active variant by weight with plenty of stock. */
        public ProductBuilder variant(int weightGrams, String packaging, String price) {
            return variant(new Variant(weightGrams, null, packaging, price, null, 100, 5, true, variants.size()));
        }

        public ProductBuilder variant(Variant variant) {
            variants.add(variant);
            return this;
        }

        public ProductRow create() {
            UUID id = jdbc.sql("""
                            INSERT INTO shop.products (category_id, product_type, origin_region, harvest_year, tax_rate,
                                                       is_active, is_featured, created_at, updated_at)
                            VALUES (:categoryId, :type, :origin, :harvestYear, 1, :active, :featured, :createdAt,
                                    :createdAt)
                            RETURNING id
                            """)
                    .param("categoryId", categoryId)
                    .param("type", type)
                    .param("origin", origin, Types.VARCHAR)
                    .param("harvestYear", harvestYear, Types.SMALLINT)
                    .param("active", active)
                    .param("featured", featured)
                    .param("createdAt", Timestamp.from(createdAt))
                    .query(UUID.class)
                    .single();
            String slug = uniqueSlug("urun");
            jdbc.sql("""
                            INSERT INTO shop.product_translations (product_id, locale, slug, name, short_description,
                                                                   description)
                            VALUES (:id, 'tr', :slug, :name, :shortDescription, :description)
                            """)
                    .param("id", id)
                    .param("slug", slug)
                    .param("name", name)
                    .param("shortDescription", shortDescription, Types.VARCHAR)
                    .param("description", description, Types.VARCHAR)
                    .update();
            List<UUID> variantIds = new ArrayList<>();
            for (Variant variant : variants) {
                variantIds.add(jdbc.sql("""
                                INSERT INTO shop.product_variants (product_id, sku, weight_grams, volume_ml, packaging,
                                    price, compare_at_price, stock_quantity, low_stock_threshold, is_active, sort_order,
                                    created_at, updated_at)
                                VALUES (:id, :sku, :weight, :volume, :packaging, :price, :compareAt, :stock,
                                        :threshold, :active, :sortOrder, now(), now())
                                RETURNING id
                                """)
                        .param("id", id)
                        .param("sku", uniqueSku())
                        .param("weight", variant.weightGrams(), Types.INTEGER)
                        .param("volume", variant.volumeMl(), Types.INTEGER)
                        .param("packaging", variant.packaging(), Types.VARCHAR)
                        .param("price", new BigDecimal(variant.price()))
                        .param(
                                "compareAt",
                                variant.compareAtPrice() == null ? null : new BigDecimal(variant.compareAtPrice()),
                                Types.NUMERIC)
                        .param("stock", variant.stock())
                        .param("threshold", variant.threshold())
                        .param("active", variant.active())
                        .param("sortOrder", variant.sortOrder())
                        .query(UUID.class)
                        .single());
            }
            for (int i = 0; i < images; i++) {
                jdbc.sql("""
                                INSERT INTO shop.product_images (product_id, storage_key, alt_text, sort_order,
                                                                 created_at)
                                VALUES (:id, :key, :alt, :sortOrder, now())
                                """)
                        .param("id", id)
                        .param("key", "products/" + id + "/" + UUID.randomUUID() + ".webp")
                        .param("alt", "Görsel " + i)
                        .param("sortOrder", i, Types.SMALLINT)
                        .update();
            }
            return new ProductRow(id, slug, variantIds);
        }
    }
}
