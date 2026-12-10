package com.kovan.shop.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.util.Objects;

/**
 * Locale-specific texts of a {@link Product}. Created and changed through the product only. The table's generated
 * {@code search_vector} column is maintained by the database and read by search queries only, so it is not mapped.
 */
@Entity
@Table(name = "product_translations")
public class ProductTranslation {

    @EmbeddedId
    private ProductTranslationId id;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, length = 120)
    private String slug;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "short_description", length = 300)
    private String shortDescription;

    /** Markdown, at most 10 000 characters. */
    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "usage_warnings", length = 1000)
    private String usageWarnings;

    @Column(name = "storage_info", length = 1000)
    private String storageInfo;

    protected ProductTranslation() {}

    ProductTranslation(
            Product product,
            String locale,
            String slug,
            String name,
            String shortDescription,
            String description,
            String usageWarnings,
            String storageInfo) {
        this.id = new ProductTranslationId(locale);
        this.product = Objects.requireNonNull(product);
        update(slug, name, shortDescription, description, usageWarnings, storageInfo);
    }

    void update(
            String slug,
            String name,
            String shortDescription,
            String description,
            String usageWarnings,
            String storageInfo) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.shortDescription = shortDescription;
        this.description = description;
        this.usageWarnings = usageWarnings;
        this.storageInfo = storageInfo;
    }

    public String getLocale() {
        return id.getLocale();
    }

    public Product getProduct() {
        return product;
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }

    public String getShortDescription() {
        return shortDescription;
    }

    public String getDescription() {
        return description;
    }

    public String getUsageWarnings() {
        return usageWarnings;
    }

    public String getStorageInfo() {
        return storageInfo;
    }
}
