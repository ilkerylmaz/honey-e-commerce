package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.application.CheckoutCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.util.UUID;

/** Body of POST /checkout (spec F4 §5.1). The note is trimmed before validation; an empty one counts as none. */
public record CheckoutRequest(
        @Schema(description = "One of the caller's addresses") @NotNull
        UUID shippingAddressId,

        @Schema(description = "One of the caller's addresses; the shipping address if absent")
        UUID billingAddressId,

        @Schema(description = "One line of text")
        @Size(max = 500)
        @Pattern(regexp = PLAIN_TEXT, message = NOTE_INVALID_CHARACTERS)
        String customerNote,

        @Schema(description = "Must be true") @NotNull @AssertTrue
        Boolean preInformationAccepted,

        @Schema(description = "Must be true") @NotNull @AssertTrue
        Boolean distanceSalesAccepted,

        @Schema(description = "The total the customer was shown") @NotNull
        BigDecimal expectedTotal) {

    /** No control or invisible format characters, as in addresses: the note is printed and read by others. */
    static final String PLAIN_TEXT = "[^\\p{Cc}\\p{Cf}]*";

    /** errors[].code of a note with such characters. */
    public static final String NOTE_INVALID_CHARACTERS = "NOTE_INVALID_CHARACTERS";

    public CheckoutRequest {
        customerNote = customerNote == null || customerNote.isBlank() ? null : customerNote.strip();
    }

    /** Only after validation. */
    public CheckoutCommand toCommand(UUID userId, UUID idempotencyKey, InetAddress ip) {
        return new CheckoutCommand(
                userId, idempotencyKey, shippingAddressId, billingAddressId, customerNote, expectedTotal, ip);
    }

    @Override
    public String toString() {
        return "CheckoutRequest[personal data omitted]";
    }
}
