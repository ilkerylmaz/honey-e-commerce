package com.kovan.shop.identity.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** A malformed token is answered like an unknown one (400 AUTH_TOKEN_INVALID), not as a validation error. */
public record VerifyEmailRequest(
        @Schema(description = "The token query parameter of the verification link") @NotNull
        String token) {

    @Override
    public String toString() {
        return "VerifyEmailRequest[token omitted]";
    }
}
