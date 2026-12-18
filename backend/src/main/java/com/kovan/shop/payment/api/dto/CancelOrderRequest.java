package com.kovan.shop.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /admin/orders/{number}/cancellation (spec F5 §5.3). The reason is trimmed before validation. */
public record CancelOrderRequest(
        @Schema(description = "One line of text, for the admins only")
        @NotNull
        @Size(min = MIN_REASON, max = MAX_REASON)
        @Pattern(regexp = PLAIN_TEXT, message = REASON_INVALID_CHARACTERS)
        String reason) {

    static final int MIN_REASON = 3;
    static final int MAX_REASON = 500;

    /** No control or invisible format characters. */
    static final String PLAIN_TEXT = "[^\\p{Cc}\\p{Cf}]*";

    /** errors[].code of a reason with such characters. */
    public static final String REASON_INVALID_CHARACTERS = "REASON_INVALID_CHARACTERS";

    public CancelOrderRequest {
        reason = reason == null ? null : reason.strip();
    }

    /** The reason may name people. */
    @Override
    public String toString() {
        return "CancelOrderRequest[reason omitted]";
    }
}
