package com.kovan.shop.payment.api.dto;

import com.kovan.shop.payment.application.StartPaymentCommand;
import com.kovan.shop.payment.domain.CardDetails;
import com.kovan.shop.payment.domain.SensitiveText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.InetAddress;
import java.util.UUID;

/**
 * Body of POST /orders/{number}/payments: the card (spec F4 §5, §5.8). Only passed on to the payment provider. Spaces in
 * the numbers do not matter.
 */
@ValidCard
public record StartPaymentRequest(
        @Schema(description = "As printed on the card")
        @NotBlank
        @Size(min = 2, max = 100)
        @Pattern(regexp = PLAIN_TEXT, message = CARD_HOLDER_INVALID)
        String cardHolderName,

        @Schema(implementation = String.class, description = "13 to 19 digits") @NotNull
        SensitiveText cardNumber,

        @Schema(implementation = String.class, description = "1 to 12", example = "03") @NotNull
        SensitiveText expireMonth,

        @Schema(implementation = String.class, description = "Four digits", example = "2030") @NotNull
        SensitiveText expireYear,

        @Schema(implementation = String.class, description = "3 digits, 4 on an American Express card") @NotNull
        SensitiveText cvc) {

    /** No control or invisible format characters. */
    static final String PLAIN_TEXT = "[^\\p{Cc}\\p{Cf}]*";

    /** errors[].code of a name with such characters. */
    static final String CARD_HOLDER_INVALID = "CARD_HOLDER_INVALID";

    public StartPaymentRequest {
        cardHolderName = cardHolderName == null ? null : cardHolderName.strip();
        cardNumber = compact(cardNumber);
        expireMonth = compact(expireMonth);
        expireYear = compact(expireYear);
        cvc = compact(cvc);
    }

    private static SensitiveText compact(SensitiveText text) {
        return text == null ? null : text.withoutSpaces();
    }

    /** Only after validation. */
    public StartPaymentCommand toCommand(UUID userId, String orderNumber, UUID idempotencyKey, InetAddress ip) {
        String month = expireMonth.reveal();
        CardDetails card = new CardDetails(
                cardHolderName,
                cardNumber,
                month.length() == 1 ? SensitiveText.of("0" + month) : expireMonth,
                expireYear,
                cvc);
        return new StartPaymentCommand(userId, orderNumber, idempotencyKey, card, ip.getHostAddress());
    }

    @Override
    public String toString() {
        return "StartPaymentRequest[card omitted]";
    }
}
