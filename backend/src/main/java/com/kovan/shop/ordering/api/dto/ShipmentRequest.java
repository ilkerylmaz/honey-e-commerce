package com.kovan.shop.ordering.api.dto;

import com.kovan.shop.ordering.domain.Shipment;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST and PUT /admin/orders/{number}/shipment (spec F5 §5.2). Trimmed; empty texts count as none. */
public record ShipmentRequest(
        @Schema(description = "One line of text")
        @Size(max = Shipment.MAX_LENGTH)
        @Pattern(regexp = CheckoutRequest.PLAIN_TEXT, message = INVALID_CHARACTERS)
        String carrier,

        @Schema(description = "One line of text")
        @Size(max = Shipment.MAX_LENGTH)
        @Pattern(regexp = CheckoutRequest.PLAIN_TEXT, message = INVALID_CHARACTERS)
        String trackingNumber) {

    /** errors[].code of a text with control or invisible format characters. */
    public static final String INVALID_CHARACTERS = "SHIPMENT_INVALID_CHARACTERS";

    public ShipmentRequest {
        carrier = stripToNull(carrier);
        trackingNumber = stripToNull(trackingNumber);
    }

    private static String stripToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Only after validation. */
    public Shipment toShipment() {
        return new Shipment(carrier, trackingNumber);
    }
}
