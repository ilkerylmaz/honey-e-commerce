package com.kovan.shop.admin.api;

import com.kovan.shop.admin.api.dto.DashboardResponse;
import com.kovan.shop.admin.application.DashboardService;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.domain.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The first page of the admin panel (spec F5 §5.6). */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasAuthority('" + Permissions.DASHBOARD_READ + "')")
@Tag(name = "admin-dashboard")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminDashboardController {

    private final DashboardService dashboards;

    AdminDashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    @Operation(
            summary = "Get the sales figures and what needs attention",
            description =
                    "Days are those of Europe/Istanbul and periods end with today. Revenue is the grand total of the"
                            + " orders paid in a period; orders cancelled or refunded since do not count.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    DashboardResponse adminGetDashboard() {
        return DashboardResponse.of(dashboards.dashboard());
    }
}
