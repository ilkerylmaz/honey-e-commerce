package com.kovan.shop.audit.api.dto;

import com.kovan.shop.audit.domain.AuditLogFilter;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Query of GET /admin/audit-logs (spec F5 §5.5). The names of actions and entity types belong to the modules that log
 * them, so an unknown one is no mistake: it finds nothing. Blank counts as none.
 */
public record AuditLogListParams(
        @Parameter(description = "Kind of entity, e.g. ORDER or PRODUCT") @Size(max = 40) @Pattern(regexp = NAME)
        String entityType,

        @Parameter(description = "The entity") UUID entityId,

        @Parameter(description = "Kind of action, e.g. ORDER_SHIPPED") @Size(max = 60) @Pattern(regexp = NAME)
        String action,

        @Parameter(description = "The admin") UUID actorUserId,

        @Parameter(description = "First day, in Istanbul") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate from,

        @Parameter(description = "Last day, included") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate to,

        @Parameter(description = "0-1000; default 0") @Min(0) @Max(MAX_PAGE)
        Integer page,

        @Parameter(description = "1-100; default 20") @Min(1) @Max(MAX_SIZE)
        Integer size) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = 1000;

    private static final String NAME = "[A-Z][A-Z0-9_]*";

    public AuditLogListParams {
        entityType = entityType == null || entityType.isBlank() ? null : entityType;
        action = action == null || action.isBlank() ? null : action;
    }

    /** Only after validation. */
    public AuditLogFilter toFilter() {
        return new AuditLogFilter(entityType, entityId, action, actorUserId, from, to);
    }

    public int pageOrDefault() {
        return page == null ? 0 : page;
    }

    public int sizeOrDefault() {
        return size == null ? DEFAULT_SIZE : size;
    }
}
