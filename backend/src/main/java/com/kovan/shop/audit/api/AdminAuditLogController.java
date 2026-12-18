package com.kovan.shop.audit.api;

import com.kovan.shop.audit.api.dto.AuditLogListParams;
import com.kovan.shop.audit.api.dto.AuditLogResponse;
import com.kovan.shop.audit.application.AuditLogService;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import com.kovan.shop.common.domain.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What admins changed, for admins (spec F5 §5.5). */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasAuthority('" + Permissions.AUDIT_READ + "')")
@Tag(name = "admin-audit-logs")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminAuditLogController {

    private final AuditLogService logs;

    AdminAuditLogController(AuditLogService logs) {
        this.logs = logs;
    }

    @Operation(summary = "List what admins changed", description = "Newest first.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    PageResponse<AuditLogResponse> adminListAuditLogs(@ParameterObject @Valid AuditLogListParams params) {
        return PageResponse.of(
                logs.list(params.toFilter(), params.pageOrDefault(), params.sizeOrDefault()), AuditLogResponse::of);
    }
}
