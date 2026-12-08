package com.kovan.shop.common.domain;

/** Custom claims of the access token (spec §5), next to the standard sub, iat, exp and iss. */
public final class AccessTokenClaims {

    /** The session: the refresh token family id. */
    public static final String SESSION = "sid";
    /** Role codes, e.g. ADMIN. */
    public static final String ROLES = "roles";
    /** Permission codes, e.g. catalog:write; they are the Spring Security authorities verbatim. */
    public static final String PERMISSIONS = "perms";

    private AccessTokenClaims() {}
}
