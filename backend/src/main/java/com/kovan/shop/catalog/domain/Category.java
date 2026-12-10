package com.kovan.shop.catalog.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A product category with its translations (ADR-0007). One level in the MVP: parent_id exists in the schema but is
 * always NULL and is not mapped (spec §2). Admin edits use {@link Version} for optimistic locking (spec §3).
 */
@Entity
@Table(name = "categories")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "category", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CategoryTranslation> translations = new ArrayList<>();

    protected Category() {}

    public Category(int sortOrder, boolean isActive, Instant now) {
        this.sortOrder = sortOrder;
        this.isActive = isActive;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /** Adds the translation of a locale, or replaces the contents of the existing one. */
    public CategoryTranslation translate(String locale, String slug, String name, String description, Instant now) {
        CategoryTranslation translation = translation(locale).orElse(null);
        if (translation == null) {
            translation = new CategoryTranslation(this, locale, slug, name, description);
            translations.add(translation);
        } else {
            translation.update(slug, name, description);
        }
        this.updatedAt = Objects.requireNonNull(now);
        return translation;
    }

    public void update(int sortOrder, boolean isActive, Instant now) {
        this.sortOrder = sortOrder;
        this.isActive = isActive;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public Optional<CategoryTranslation> translation(String locale) {
        return translations.stream().filter(t -> t.getLocale().equals(locale)).findFirst();
    }

    public UUID getId() {
        return id;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return isActive;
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

    public List<CategoryTranslation> getTranslations() {
        return Collections.unmodifiableList(translations);
    }
}
