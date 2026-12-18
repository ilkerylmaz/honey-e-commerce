package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.domain.AdminUserSummary;
import com.kovan.shop.identity.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An account in the admin's list (spec F5 §5.4). */
public record AdminUserSummaryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(description = "Not every account has a name")
        String firstName,

        String lastName,

        @Schema(description = "Missing for a deleted account")
        String email,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UserStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    public static AdminUserSummaryResponse of(AdminUserSummary user) {
        return new AdminUserSummaryResponse(
                user.id(),
                user.firstName(),
                user.lastName(),
                user.email(),
                user.status(),
                user.roles(),
                user.createdAt());
    }

    @Override
    public String toString() {
        return "AdminUserSummaryResponse[id=" + id + "]";
    }
}
