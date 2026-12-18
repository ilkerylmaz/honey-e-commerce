package com.kovan.shop.audit.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Something an admin changed (spec F5 §5.5).
 *
 * @param action a name the publishing module gave it, like {@code entityType}; this module knows none of them
 * @param entityLabel what the entity was called then; null for a user
 * @param before the fields that changed, as they were; empty if there was nothing before
 * @param after the fields that changed, as they became; empty if nothing is left
 * @param ip of the admin; null if it was not done by a request
 */
public record AuditLog(
        UUID id,
        Instant createdAt,
        UUID actorUserId,
        String action,
        String entityType,
        UUID entityId,
        String entityLabel,
        Map<String, Object> before,
        Map<String, Object> after,
        String ip) {

    /** An IP address is personal data. */
    @Override
    public String toString() {
        return "AuditLog[id=" + id + ", action=" + action + "]";
    }
}
