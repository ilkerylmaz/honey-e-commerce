package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.api.validation.AcceptablePassword;
import com.kovan.shop.identity.api.validation.PasswordCandidate;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * The password policy is checked here except "not the e-mail itself", which needs the account and is checked by the
 * service (same error shape, field {@code newPassword}).
 */
@AcceptablePassword(field = "newPassword")
public record ResetPasswordRequest(
        @Schema(description = "The token query parameter of the reset link") @NotNull
        String token,

        @Schema(description = "10+ characters, at most 72 UTF-8 bytes, not a common password, not the e-mail") @NotNull
        String newPassword)
        implements PasswordCandidate {

    @Override
    public String password() {
        return newPassword;
    }

    @Override
    public String email() {
        return null;
    }

    @Override
    public String toString() {
        return "ResetPasswordRequest[token and password omitted]";
    }
}
