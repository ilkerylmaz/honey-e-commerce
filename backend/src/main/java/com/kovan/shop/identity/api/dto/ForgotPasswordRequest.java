package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.domain.EmailAddress;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The e-mail is trimmed and lower-cased before validation. */
public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = 254) String email) {

    public ForgotPasswordRequest {
        email = EmailAddress.normalize(email);
    }

    @Override
    public String toString() {
        return "ForgotPasswordRequest[email omitted]";
    }
}
