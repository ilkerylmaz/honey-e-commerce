package com.kovan.shop.identity.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** POST /me/deletion. The password is only compared with the account; its maximum length only bounds the request. */
public record AccountDeletionRequest(
        @Schema(description = "The account's current password") @NotBlank @Size(max = 128)
        String password) {

    @Override
    public String toString() {
        return "AccountDeletionRequest[password omitted]";
    }
}
