package com.kovan.shop.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An account in the admin's list.
 *
 * @param email null for a deleted account, which has none any more
 * @param roles codes, sorted
 */
public record AdminUserSummary(
        UUID id,
        String firstName,
        String lastName,
        String email,
        UserStatus status,
        List<String> roles,
        Instant createdAt) {

    public AdminUserSummary {
        roles = List.copyOf(roles);
    }

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "AdminUserSummary[id=" + id + "]";
    }
}
