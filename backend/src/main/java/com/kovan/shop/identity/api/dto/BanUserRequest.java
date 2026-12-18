package com.kovan.shop.identity.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /admin/users/{id}/ban (spec F5 §5.4). The reason is trimmed before validation. */
public record BanUserRequest(
        @Schema(description = "One line of text, for the admins only")
        @NotNull
        @Size(min = 3, max = 500)
        @Pattern(regexp = AddressRequest.PLAIN_TEXT, message = REASON_INVALID_CHARACTERS)
        String reason) {

    /** errors[].code of a reason with control or invisible format characters. */
    public static final String REASON_INVALID_CHARACTERS = "REASON_INVALID_CHARACTERS";

    public BanUserRequest {
        reason = reason == null ? null : reason.strip();
    }

    /** The reason may name people. */
    @Override
    public String toString() {
        return "BanUserRequest[reason omitted]";
    }
}
