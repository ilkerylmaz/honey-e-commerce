package com.kovan.shop.identity.application;

import com.kovan.shop.identity.domain.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An account as an admin sees it (spec F5 §5.4).
 *
 * @param email null for a deleted account
 * @param roles codes, sorted
 * @param lockedUntil end of the login lockout; null if there is none now
 * @param ban null unless the account is banned, and for one banned before bans were recorded
 */
public record AdminUserView(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String phone,
        UserStatus status,
        List<String> roles,
        Instant createdAt,
        Instant emailVerifiedAt,
        Instant lockedUntil,
        boolean commercialMessageConsent,
        Ban ban) {

    public AdminUserView {
        roles = List.copyOf(roles);
    }

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "AdminUserView[id=" + id + "]";
    }

    /** @param bannedByEmail null if the admin's account was deleted since */
    public record Ban(Instant bannedAt, String reason, String bannedByEmail) {

        @Override
        public String toString() {
            return "Ban[bannedAt=" + bannedAt + "]";
        }
    }
}
