package com.kovan.shop.catalog.domain;

/**
 * Order of the storefront product list (spec §3, §5.1). The constants are lower case because they are the query values
 * ({@code sort=newest}) and Spring binds enums by exact name.
 */
public enum ProductSort {
    /** Featured first, then newest, then id. The default without {@code q}. */
    featured,
    /** Newest first, then id. */
    newest,
    /** Best search match first. Only with {@code q}, where it is the default. */
    relevance
}
