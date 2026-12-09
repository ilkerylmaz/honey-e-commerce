package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.application.ProfileView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Spec §6 "Profil yanıtı". No password hash, token or lockout data. */
public record ProfileResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String email,
        String firstName,
        String lastName,
        @Schema(description = "+90 and 10 digits") String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailVerified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean commercialMessageConsent,

        @Schema(description = "Role codes, e.g. CUSTOMER", requiredMode = Schema.RequiredMode.REQUIRED)
        List<String> roles,

        @Schema(description = "Permission codes, e.g. catalog:write", requiredMode = Schema.RequiredMode.REQUIRED)
        List<String> permissions,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    public static ProfileResponse of(ProfileView view) {
        return new ProfileResponse(
                view.id(),
                view.email(),
                view.firstName(),
                view.lastName(),
                view.phone(),
                view.emailVerified(),
                view.commercialMessageConsent(),
                view.roles(),
                view.permissions(),
                view.createdAt());
    }

    @Override
    public String toString() {
        return "ProfileResponse[id=" + id + "]";
    }
}
