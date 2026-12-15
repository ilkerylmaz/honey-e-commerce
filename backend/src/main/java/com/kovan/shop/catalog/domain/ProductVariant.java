package com.kovan.shop.catalog.domain;

import com.kovan.shop.catalog.Packaging;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A sellable size of a product: weight, volume or both, optionally a packaging (spec §3). Prices include VAT. Never
 * deleted, only deactivated. Stock and price edits use {@link Version} for optimistic locking (spec §3). The database
 * allows one variant per (product, weight, volume, packaging); see product_variants_size_uk.
 */
@Entity
@Table(name = "product_variants")
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "weight_grams")
    private Integer weightGrams;

    @Column(name = "volume_ml")
    private Integer volumeMl;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Packaging packaging;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "compare_at_price", precision = 12, scale = 2)
    private BigDecimal compareAtPrice;

    @Column(name = "stock_quantity", nullable = false)
    private int stockQuantity;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected ProductVariant() {}

    /** Created through {@link Product#addVariant}. Active from the start. */
    ProductVariant(
            Product product,
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int stockQuantity,
            int lowStockThreshold,
            int sortOrder,
            Instant now) {
        this.product = Objects.requireNonNull(product);
        this.sku = Objects.requireNonNull(sku);
        this.weightGrams = weightGrams;
        this.volumeMl = volumeMl;
        this.packaging = packaging;
        this.price = Objects.requireNonNull(price);
        this.compareAtPrice = compareAtPrice;
        this.stockQuantity = stockQuantity;
        this.lowStockThreshold = lowStockThreshold;
        this.sortOrder = sortOrder;
        this.isActive = true;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public void update(
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int lowStockThreshold,
            int sortOrder,
            boolean isActive,
            Instant now) {
        this.sku = Objects.requireNonNull(sku);
        this.weightGrams = weightGrams;
        this.volumeMl = volumeMl;
        this.packaging = packaging;
        this.price = Objects.requireNonNull(price);
        this.compareAtPrice = compareAtPrice;
        this.lowStockThreshold = lowStockThreshold;
        this.sortOrder = sortOrder;
        this.isActive = isActive;
        this.updatedAt = Objects.requireNonNull(now);
    }

    /** Absolute stock assignment (spec §3); there is no delta update. */
    public void changeStock(int quantity, Instant now) {
        this.stockQuantity = quantity;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public UUID getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public String getSku() {
        return sku;
    }

    public Integer getWeightGrams() {
        return weightGrams;
    }

    public Integer getVolumeMl() {
        return volumeMl;
    }

    public Packaging getPackaging() {
        return packaging;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public BigDecimal getCompareAtPrice() {
        return compareAtPrice;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public int getLowStockThreshold() {
        return lowStockThreshold;
    }

    public boolean isActive() {
        return isActive;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
