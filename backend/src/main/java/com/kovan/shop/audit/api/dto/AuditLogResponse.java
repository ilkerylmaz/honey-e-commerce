package com.kovan.shop.audit.api.dto;

import com.kovan.shop.audit.application.AuditLogView;
import com.kovan.shop.audit.domain.AuditLog;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Something an admin changed (spec F5 §5.5). */
public record AuditLogResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "The admin")
        UUID actorUserId,

        @Schema(description = "The admin's address now; missing if the account was deleted")
        String actorEmail,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "E.g. ORDER_SHIPPED; new ones may come at any time")
        String action,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "E.g. ORDER; new ones may come at any time")
        String entityType,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "The entity may be deleted by now")
        UUID entityId,

        @Schema(description = "What the entity was called then, e.g. an order's number; missing for a user")
        String entityLabel,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "The fields that changed, as they were; empty if there was nothing before")
        Map<String, Object> before,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "The fields that changed, as they became; empty if nothing is left")
        Map<String, Object> after,

        @Schema(description = "Where the request came from; missing if there was none")
        String ip) {

    public static AuditLogResponse of(AuditLogView view) {
        AuditLog log = view.log();
        return new AuditLogResponse(
                log.id(),
                log.createdAt(),
                log.actorUserId(),
                view.actorEmail(),
                log.action(),
                log.entityType(),
                log.entityId(),
                log.entityLabel(),
                log.before(),
                log.after(),
                log.ip());
    }

    @Override
    public String toString() {
        return "AuditLogResponse[id=" + id + "]";
    }
}
