package com.kovan.shop.catalog.domain;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.ProductType;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A product with its translations, variants and images. Never deleted, only deactivated (spec §3); a new product is
 * inactive. Admin edits use {@link Version} for optimistic locking (spec §3). The business rules (at least one {@code
 * tr} translation, an active variant before activation, at most 8 images) belong to the services; the database
 * enforces the value constraints. {@code analysis_report_key} and {@code search_vector} are not mapped.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 30)
    private ProductType productType;

    @Column(name = "origin_region", length = 100)
    private String originRegion;

    @Column(name = "harvest_year")
    private Short harvestYear;

    /** VAT percentage: 0, 1, 10 or 20. Prices include it. */
    @Column(name = "tax_rate", nullable = false)
    private short taxRate;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "is_featured", nullable = false)
    private boolean isFeatured;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductTranslation> translations = new ArrayList<>();

    /** Variants are never deleted, so no orphan removal; they have their own version. */
    @OneToMany(
            mappedBy = "product",
            cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @OrderBy("sortOrder, createdAt")
    private List<ProductVariant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<ProductImage> images = new ArrayList<>();

    protected Product() {}

    public Product(
            Category category,
            ProductType productType,
            String originRegion,
            Integer harvestYear,
            int taxRate,
            boolean isFeatured,
            Instant now) {
        this.category = Objects.requireNonNull(category);
        this.productType = Objects.requireNonNull(productType);
        this.originRegion = originRegion;
        this.harvestYear = toShort(harvestYear);
        this.taxRate = (short) taxRate;
        this.isFeatured = isFeatured;
        this.isActive = false;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public void update(
            Category category,
            ProductType productType,
            String originRegion,
            Integer harvestYear,
            int taxRate,
            boolean isFeatured,
            Instant now) {
        this.category = Objects.requireNonNull(category);
        this.productType = Objects.requireNonNull(productType);
        this.originRegion = originRegion;
        this.harvestYear = toShort(harvestYear);
        this.taxRate = (short) taxRate;
        this.isFeatured = isFeatured;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public void activate(Instant now) {
        changeActive(true, now);
    }

    public void deactivate(Instant now) {
        changeActive(false, now);
    }

    /** Adds the translation of a locale, or replaces the contents of the existing one. */
    public ProductTranslation translate(
            String locale,
            String slug,
            String name,
            String shortDescription,
            String description,
            String usageWarnings,
            String storageInfo,
            Instant now) {
        ProductTranslation translation = translation(locale).orElse(null);
        if (translation == null) {
            translation = new ProductTranslation(
                    this, locale, slug, name, shortDescription, description, usageWarnings, storageInfo);
            translations.add(translation);
        } else {
            translation.update(slug, name, shortDescription, description, usageWarnings, storageInfo);
        }
        this.updatedAt = Objects.requireNonNull(now);
        return translation;
    }

    public ProductVariant addVariant(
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
        ProductVariant variant = new ProductVariant(
                this,
                sku,
                weightGrams,
                volumeMl,
                packaging,
                price,
                compareAtPrice,
                stockQuantity,
                lowStockThreshold,
                sortOrder,
                now);
        variants.add(variant);
        return variant;
    }

    /** Appends an image at the given position (0 is the cover); keeping positions dense is the caller's job. */
    public ProductImage addImage(String storageKey, String altText, int sortOrder, Instant now) {
        ProductImage image = new ProductImage(this, storageKey, altText, sortOrder, now);
        images.add(image);
        return image;
    }

    public void removeImage(ProductImage image) {
        images.remove(image);
    }

    public Optional<ProductTranslation> translation(String locale) {
        return translations.stream().filter(t -> t.getLocale().equals(locale)).findFirst();
    }

    public UUID getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public ProductType getProductType() {
        return productType;
    }

    public String getOriginRegion() {
        return originRegion;
    }

    public Integer getHarvestYear() {
        return harvestYear == null ? null : harvestYear.intValue();
    }

    public int getTaxRate() {
        return taxRate;
    }

    public boolean isActive() {
        return isActive;
    }

    public boolean isFeatured() {
        return isFeatured;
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

    public List<ProductTranslation> getTranslations() {
        return Collections.unmodifiableList(translations);
    }

    public List<ProductVariant> getVariants() {
        return Collections.unmodifiableList(variants);
    }

    public List<ProductImage> getImages() {
        return Collections.unmodifiableList(images);
    }

    private void changeActive(boolean active, Instant now) {
        if (isActive != active) {
            isActive = active;
            updatedAt = Objects.requireNonNull(now);
        }
    }

    private static Short toShort(Integer value) {
        return value == null ? null : value.shortValue();
    }
}
