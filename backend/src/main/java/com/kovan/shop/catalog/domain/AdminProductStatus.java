package com.kovan.shop.catalog.domain;

/**
 * Status filter of the admin product list (spec §6). The constants are lower case because they are the query values
 * ({@code status=out_of_stock}) and Spring binds enums by exact name.
 */
public enum AdminProductStatus {
    all,
    active,
    inactive,
    /** No active variant has stock. */
    out_of_stock
}
