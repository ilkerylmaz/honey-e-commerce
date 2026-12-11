package com.kovan.shop.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An image of a product. sort_order is 0..7 and 0 is the cover (spec §3). The (product, sort_order) uniqueness is
 * checked at commit, so positions can be swapped inside one transaction. storage_key never contains the uploaded file
 * name (spec §4).
 */
@Entity
@Table(name = "product_images")
public class ProductImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "storage_key", nullable = false, updatable = false)
    private String storageKey;

    @Column(name = "alt_text", length = 200)
    private String altText;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProductImage() {}

    /** Created through {@link Product#addImage} or {@link #of}. */
    ProductImage(Product product, String storageKey, String altText, int sortOrder, Instant now) {
        this.product = Objects.requireNonNull(product);
        this.storageKey = Objects.requireNonNull(storageKey);
        this.altText = altText;
        this.sortOrder = (short) sortOrder;
        this.createdAt = Objects.requireNonNull(now);
    }

    /**
     * A new image of {@code product}, to be persisted on its own. Unlike {@link Product#addImage} it leaves the
     * product's images collection alone, so {@code product} may be an uninitialized reference and the product's
     * {@code version} does not change: image edits do not conflict with an admin editing the product's fields.
     */
    public static ProductImage of(Product product, String storageKey, String altText, int sortOrder, Instant now) {
        return new ProductImage(product, storageKey, altText, sortOrder, now);
    }

    public void moveTo(int sortOrder) {
        this.sortOrder = (short) sortOrder;
    }

    public void changeAltText(String altText) {
        this.altText = altText;
    }

    public UUID getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getAltText() {
        return altText;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
