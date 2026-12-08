package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.domain.EmailAddress;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The e-mail is trimmed and lower-cased. The password is only checked against the account, not the policy. */
public record LoginRequest(
        @NotBlank @Size(max = 254) String email, @NotBlank String password) {

    public LoginRequest {
        email = EmailAddress.normalize(email);
    }

    @Override
    public String toString() {
        return "LoginRequest[credentials omitted]";
    }
}
