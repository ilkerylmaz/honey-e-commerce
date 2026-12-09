package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.api.validation.AcceptablePassword;
import com.kovan.shop.identity.api.validation.PasswordCandidate;
import com.kovan.shop.identity.api.validation.PersonName;
import com.kovan.shop.identity.domain.EmailAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Spec §6 and §6.2. E-mail is trimmed and lower-cased, names are trimmed, before validation. */
@AcceptablePassword
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,

        @Schema(description = "10+ characters, at most 72 UTF-8 bytes, not a common password, not the e-mail") @NotNull
        String password,

        @Schema(description = "Letters (any script, with marks), spaces and . ' - only")
        @NotBlank
        @Size(max = PersonName.MAX_LENGTH)
        @Pattern(regexp = PersonName.PATTERN, message = PersonName.INVALID_CHARACTERS)
        String firstName,

        @Schema(description = "Letters (any script, with marks), spaces and . ' - only")
        @NotBlank
        @Size(max = PersonName.MAX_LENGTH)
        @Pattern(regexp = PersonName.PATTERN, message = PersonName.INVALID_CHARACTERS)
        String lastName,

        @Schema(description = "Must be true") @NotNull @AssertTrue
        Boolean acceptMembershipAgreement,

        @Schema(description = "Must be true") @NotNull @AssertTrue
        Boolean acceptPrivacyNotice,

        @Schema(description = "Optional consent to commercial electronic messages; false when absent")
        Boolean commercialMessageConsent)
        implements PasswordCandidate {

    public RegisterRequest {
        email = EmailAddress.normalize(email);
        firstName = PersonName.strip(firstName);
        lastName = PersonName.strip(lastName);
    }

    public boolean wantsCommercialMessages() {
        return Boolean.TRUE.equals(commercialMessageConsent);
    }

    @Override
    public String toString() {
        return "RegisterRequest[password and personal data omitted]";
    }
}
