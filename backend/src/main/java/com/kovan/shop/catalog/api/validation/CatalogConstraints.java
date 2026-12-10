package com.kovan.shop.catalog.api.validation;

import java.util.Set;

/** Field rules shared by the catalog requests (spec §3, §6.2), matching the V8 schema checks. */
public final class CatalogConstraints {

    /** Lower-case words joined by single hyphens; 1-120 characters. */
    public static final String SLUG_PATTERN = "^[a-z0-9]+(-[a-z0-9]+)*$";

    public static final int SLUG_MAX = 120;

    /**
     * Product slugs that would collide with a fixed path: {@code /products/filters} is matched before
     * {@code /products/{slug}}. Rejected like a slug in use, 409 PRODUCT_SLUG_TAKEN (spec §6.1); enforced by the service.
     */
    public static final Set<String> RESERVED_PRODUCT_SLUGS = Set.of("filters");

    /** Upper-case letters, digits and hyphens, not starting with a hyphen; at most 64 characters. */
    public static final String SKU_PATTERN = "^[A-Z0-9][A-Z0-9-]*$";

    public static final int SKU_MAX = 64;

    /** Prices: more than 0, two decimals, at most 9 999 999.99. */
    public static final String PRICE_MIN_EXCLUSIVE = "0";

    public static final int PRICE_INTEGER_DIGITS = 7;
    public static final int PRICE_FRACTION_DIGITS = 2;

    public static final int STOCK_MAX = 1_000_000;

    public static final int ALT_TEXT_MAX = 200;

    private CatalogConstraints() {}
}
