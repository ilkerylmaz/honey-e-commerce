package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.application.AdminUserView;
import com.kovan.shop.identity.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An account for the admins (spec F5 §5.4). Its addresses are not shown; an order has its own. */
public record AdminUserResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(description = "Not every account has a name")
        String firstName,

        String lastName,

        @Schema(description = "Missing for a deleted account")
        String email,

        String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UserStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,

        @Schema(description = "Missing if the e-mail is not verified")
        Instant emailVerifiedAt,

        @Schema(description = "No login before this time, after too many wrong passwords; missing if not locked")
        Instant lockedUntil,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean commercialMessageConsent,

        @Schema(description = "Missing unless the account is banned")
        BanResponse ban) {

    public static AdminUserResponse of(AdminUserView user) {
        return new AdminUserResponse(
                user.id(),
                user.firstName(),
                user.lastName(),
                user.email(),
                user.phone(),
                user.status(),
                user.roles(),
                user.createdAt(),
                user.emailVerifiedAt(),
                user.lockedUntil(),
                user.commercialMessageConsent(),
                BanResponse.of(user.ban()));
    }

    @Override
    public String toString() {
        return "AdminUserResponse[id=" + id + "]";
    }

    /** When, why and by whom an account was banned. */
    @Schema(name = "BanResponse")
    public record BanResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant bannedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reason,

            @Schema(description = "The admin's e-mail; missing if that account was deleted since")
            String bannedBy) {

        private static BanResponse of(AdminUserView.Ban ban) {
            return ban == null ? null : new BanResponse(ban.bannedAt(), ban.reason(), ban.bannedByEmail());
        }

        @Override
        public String toString() {
            return "BanResponse[bannedAt=" + bannedAt + "]";
        }
    }
}
