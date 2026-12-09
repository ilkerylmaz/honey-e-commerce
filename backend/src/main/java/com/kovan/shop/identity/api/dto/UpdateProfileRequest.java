package com.kovan.shop.identity.api.dto;

import com.kovan.shop.identity.api.validation.PersonName;
import com.kovan.shop.identity.api.validation.Phone;
import com.kovan.shop.identity.application.ProfileUpdate;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * PATCH /me (spec §6, §6.2). Every field is optional: absent or null leaves it as it is. Names are trimmed and must then
 * be 1–50 characters (an empty name fails with {@code Size}). {@code phone: ""} clears the phone.
 */
public record UpdateProfileRequest(
        @Schema(description = "Letters (any script, with marks), spaces and . ' - only")
        @Size(min = 1, max = PersonName.MAX_LENGTH)
        @Pattern(regexp = PersonName.PATTERN, message = PersonName.INVALID_CHARACTERS)
        String firstName,

        @Schema(description = "Letters (any script, with marks), spaces and . ' - only")
        @Size(min = 1, max = PersonName.MAX_LENGTH)
        @Pattern(regexp = PersonName.PATTERN, message = PersonName.INVALID_CHARACTERS)
        String lastName,

        @Schema(description = "+90 and 10 digits; an empty string clears the phone") @Phone
        String phone,

        @Schema(description = "Consent to commercial electronic messages")
        Boolean commercialMessageConsent) {

    public UpdateProfileRequest {
        firstName = PersonName.strip(firstName);
        lastName = PersonName.strip(lastName);
    }

    public ProfileUpdate toUpdate() {
        return new ProfileUpdate(firstName, lastName, phone, commercialMessageConsent);
    }

    @Override
    public String toString() {
        return "UpdateProfileRequest[personal data omitted]";
    }
}
