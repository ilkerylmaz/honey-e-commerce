package com.kovan.shop.identity.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A malformed token is answered like an unknown one (400 AUTH_TOKEN_INVALID), not as a validation error. The password is
 * only checked against the account, not the policy; a wrong one gets the same answer as an invalid token. Its
 * maximum length is generous (a valid password has at most 72 UTF-8 bytes) and only bounds the request.
 */
public record VerifyEmailRequest(
        @Schema(description = "The token query parameter of the verification link") @NotNull
        String token,

        @Schema(description = "The account's current password") @NotBlank @Size(max = 128)
        String password) {

    @Override
    public String toString() {
        return "VerifyEmailRequest[token and password omitted]";
    }
}
