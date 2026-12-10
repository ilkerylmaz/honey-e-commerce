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

/** Locale-specific texts of a {@link Category}. Created and changed through the category only. */
@Entity
@Table(name = "category_translations")
public class CategoryTranslation {

    @EmbeddedId
    private CategoryTranslationId id;

    @MapsId("categoryId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 120)
    private String slug;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    protected CategoryTranslation() {}

    CategoryTranslation(Category category, String locale, String slug, String name, String description) {
        this.id = new CategoryTranslationId(locale);
        this.category = Objects.requireNonNull(category);
        update(slug, name, description);
    }

    void update(String slug, String name, String description) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.description = description;
    }

    public String getLocale() {
        return id.getLocale();
    }

    public Category getCategory() {
        return category;
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }
}
