package com.kovan.shop.common.domain;

import java.util.List;

/**
 * Permission codes seeded by V3 (PLAN §7.3). They are the Spring Security authorities verbatim. Keep in sync with the
 * shop.permissions table; PermissionsTest checks it.
 */
public final class Permissions {

    public static final String CATALOG_WRITE = "catalog:write";
    public static final String ORDER_MANAGE = "order:manage";
    public static final String USER_MANAGE = "user:manage";
    public static final String DASHBOARD_READ = "dashboard:read";
    public static final String SETTINGS_WRITE = "settings:write";
    public static final String AUDIT_READ = "audit:read";

    /** Every permission; holding any one of them is the entry ticket to /api/v1/admin/**. */
    public static final List<String> ALL =
            List.of(CATALOG_WRITE, ORDER_MANAGE, USER_MANAGE, DASHBOARD_READ, SETTINGS_WRITE, AUDIT_READ);

    private Permissions() {}
}
