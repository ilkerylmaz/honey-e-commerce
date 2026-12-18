package com.kovan.shop.identity.domain;

/**
 * Which accounts an admin wants to see (spec F5 §5.4). All conditions have to be met.
 *
 * @param status null for all but the deleted ones
 * @param role a role's code; null for all
 * @param q part of the name or of the e-mail; null for all
 */
public record AdminUserFilter(UserStatus status, String role, String q) {

    /** The searched text is a name or an address. */
    @Override
    public String toString() {
        return "AdminUserFilter[status=" + status + ", role=" + role + "]";
    }
}
