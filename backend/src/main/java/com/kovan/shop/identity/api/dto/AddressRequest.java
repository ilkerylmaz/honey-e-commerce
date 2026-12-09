package com.kovan.shop.identity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kovan.shop.identity.api.validation.Phone;
import com.kovan.shop.identity.application.AddressCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An address for POST and PUT /me/addresses (spec §6, §6.2). Texts are trimmed before validation; an empty postal code
 * counts as none. An unknown {@code districtId} fails with 400 VALIDATION_FAILED, errors[].code DISTRICT_NOT_FOUND.
 */
public record AddressRequest(
        @NotBlank @Size(max = 30) @Pattern(regexp = PLAIN_TEXT, message = ADDRESS_INVALID_CHARACTERS)
        String title,

        @Schema(description = "Recipient")
        @NotBlank
        @Size(max = 100)
        @Pattern(regexp = PLAIN_TEXT, message = ADDRESS_INVALID_CHARACTERS)
        String fullName,

        @Schema(description = "+90 and 10 digits") @NotBlank @Phone
        String phone,

        @Schema(description = "From GET /locations/cities/{id}/districts") @NotNull
        Integer districtId,

        @NotBlank @Size(min = 10, max = 250) @Pattern(regexp = PLAIN_TEXT, message = ADDRESS_INVALID_CHARACTERS)
        String addressLine,

        @Schema(description = "5 digits") @Pattern(regexp = "[0-9]{5}")
        String postalCode,

        @Schema(
                description = "Make this the default address. false on the default address is ignored: move the"
                        + " default by sending true for another address. The first address always becomes the"
                        + " default.")
        @JsonProperty("isDefault")
        Boolean isDefault) {

    /**
     * No control characters (NUL, line breaks, ...) and no invisible format characters (such as U+202E, which reverses
     * the text on a shipping label). Empty is left to the other rules.
     */
    static final String PLAIN_TEXT = "[^\\p{Cc}\\p{Cf}]*";

    /** errors[].code of a title, recipient or address line with such characters. */
    public static final String ADDRESS_INVALID_CHARACTERS = "ADDRESS_INVALID_CHARACTERS";

    public AddressRequest {
        title = strip(title);
        fullName = strip(fullName);
        addressLine = strip(addressLine);
        postalCode = postalCode == null || postalCode.isBlank() ? null : postalCode.strip();
    }

    /** Only after validation: {@code districtId} must not be null. */
    public AddressCommand toCommand() {
        return new AddressCommand(
                title, fullName, phone, districtId, addressLine, postalCode, Boolean.TRUE.equals(isDefault));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    @Override
    public String toString() {
        return "AddressRequest[personal data omitted]";
    }
}
