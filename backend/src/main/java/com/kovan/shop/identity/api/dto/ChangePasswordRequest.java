package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.api.validation.AcceptablePassword;
import com.kovan.shop.identity.api.validation.PasswordCandidate;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The new password meets the policy here except "not the e-mail itself", which the service checks (same error shape,
 * field {@code newPassword}). The current password is only compared with the account; its maximum length only bounds
 * the request.
 */
@AcceptablePassword(field = "newPassword")
public record ChangePasswordRequest(
        @Schema(description = "The account's current password") @NotBlank @Size(max = 128)
        String currentPassword,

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
        return "ChangePasswordRequest[passwords omitted]";
    }
}
