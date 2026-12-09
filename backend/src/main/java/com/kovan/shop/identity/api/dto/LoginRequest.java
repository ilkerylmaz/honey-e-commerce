package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.domain.EmailAddress;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The e-mail is trimmed and lower-cased. The password is only checked against the account, not the policy; its maximum
 * length is generous (a valid password has at most 72 UTF-8 bytes) and only bounds the request, before any lookup, so
 * the answer does not depend on the account.
 */
public record LoginRequest(
        @NotBlank @Size(max = 254) String email,

        @NotBlank @Size(max = LoginRequest.MAX_PASSWORD_LENGTH)
        String password) {

    public static final int MAX_PASSWORD_LENGTH = 1024;

    public LoginRequest {
        email = EmailAddress.normalize(email);
    }

    @Override
    public String toString() {
        return "LoginRequest[credentials omitted]";
    }
}
