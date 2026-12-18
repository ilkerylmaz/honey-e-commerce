package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.api.dto.AdminUserListParams;
import com.kovan.shop.identity.api.dto.AdminUserResponse;
import com.kovan.shop.identity.api.dto.AdminUserSummaryResponse;
import com.kovan.shop.identity.api.dto.BanUserRequest;
import com.kovan.shop.identity.application.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Every account, for admins (spec F5 §5.4). */
@RestController
@RequestMapping(AdminUserController.PATH)
@PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
@Tag(name = "admin-users")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminUserController {

    static final String PATH = "/api/v1/admin/users";

    private static final String DENIED =
            "AUTH_ACCESS_DENIED, AUTH_ACCOUNT_DISABLED (banned since the token was issued)";
    private static final String NOT_FOUND = "RESOURCE_NOT_FOUND (unknown or deleted)";

    private final AdminUserService users;

    AdminUserController(AdminUserService users) {
        this.users = users;
    }

    @Operation(
            summary = "List all accounts",
            description = "Newest first. Deleted accounts only come if their status is asked for.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    PageResponse<AdminUserSummaryResponse> adminListUsers(@ParameterObject @Valid AdminUserListParams params) {
        return PageResponse.of(
                users.list(params.toFilter(), params.pageOrDefault(), params.sizeOrDefault()),
                AdminUserSummaryResponse::of);
    }

    @Operation(
            summary = "Get any account",
            description = "Its orders come from GET /admin/orders?userId=, which asks for order:manage.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @GetMapping("/{id}")
    AdminUserResponse adminGetUser(@PathVariable UUID id) {
        return AdminUserResponse.of(users.get(id));
    }

    @Operation(
            summary = "Ban an account",
            description = "Ends its sessions and cancels its unpaid order; paid orders go on. The user gets no e-mail.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (REASON_INVALID_CHARACTERS)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = NOT_FOUND)
    @ApiResponse(
            responseCode = "409",
            description = "USER_STATUS_CONFLICT (banned already), USER_SELF_CHANGE, ACCOUNT_LAST_ADMIN")
    @PostMapping(path = "/{id}/ban", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminBanUser(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody BanUserRequest request) {
        users.ban(admin(principal), id, request.reason());
    }

    @Operation(
            summary = "Lift a ban",
            description = "The account is ACTIVE again, or PENDING_VERIFICATION if its e-mail is not verified. It keeps"
                    + " its roles.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = NOT_FOUND)
    @ApiResponse(responseCode = "409", description = "USER_STATUS_CONFLICT (not banned)")
    @DeleteMapping("/{id}/ban")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminUnbanUser(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        users.unban(admin(principal), id);
    }

    @Operation(
            summary = "Make an account an admin",
            description = "The permissions come with its next access token. Does nothing if it is one already.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = NOT_FOUND)
    @ApiResponse(responseCode = "409", description = "USER_STATUS_CONFLICT (not ACTIVE)")
    @PutMapping("/{id}/admin-role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminGrantAdminRole(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        users.grantAdmin(admin(principal), id);
    }

    @Operation(
            summary = "Take the admin role away",
            description = "Ends the sessions of the account, which goes on as a customer. Does nothing if it is no"
                    + " admin.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = NOT_FOUND)
    @ApiResponse(responseCode = "409", description = "USER_SELF_CHANGE, ACCOUNT_LAST_ADMIN")
    @DeleteMapping("/{id}/admin-role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminRevokeAdminRole(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        users.revokeAdmin(admin(principal), id);
    }

    /** The access token's subject is the user id (spec F1 §7). */
    private static UUID admin(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
