package com.kovan.shop.catalog.api.admin;

import com.kovan.shop.common.domain.Permissions;

/** Shared by the admin catalog controllers (spec F2 §6). */
final class AdminCatalogPaths {

    static final String ADMIN = "/api/v1/admin";

    /** Every admin catalog endpoint needs this; class-level on each controller. */
    static final String CATALOG_WRITE = "hasAuthority('" + Permissions.CATALOG_WRITE + "')";

    static final String TAG = "admin-catalog";

    private AdminCatalogPaths() {}
}
