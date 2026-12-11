package com.kovan.shop.catalog.domain;

import java.util.Set;

/** Rules on product slugs that the services enforce (spec §3 "Slug", §6.1). */
public final class ProductSlugs {

    /**
     * Slugs that would collide with a fixed path: {@code /products/filters} is matched before
     * {@code /products/{slug}}. Treated like a slug in use, 409 PRODUCT_SLUG_TAKEN.
     */
    public static final Set<String> RESERVED = Set.of("filters");

    private ProductSlugs() {}

    public static boolean isReserved(String slug) {
        return RESERVED.contains(slug);
    }
}
