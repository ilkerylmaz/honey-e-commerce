package com.kovan.shop.payment.api;

import com.kovan.shop.common.api.ClientAddress;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.payment.api.dto.StartPaymentRequest;
import com.kovan.shop.payment.api.dto.StartPaymentResponse;
import com.kovan.shop.payment.application.PaymentStart;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Pays the caller's orders by card (spec F4 §5.4). */
@RestController
@RequestMapping("/api/v1/orders/{number}/payments")
@Tag(name = "payments")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class PaymentController {

    private final PaymentStart payments;
    private final PaymentRateLimits rateLimits;

    PaymentController(PaymentStart payments, PaymentRateLimits rateLimits) {
        this.payments = payments;
        this.rateLimits = rateLimits;
    }

    @Operation(
            summary = "Start paying an order",
            description = "Charges nothing yet: the answer takes the customer to the bank's 3D Secure page, which sends"
                    + " them to the frontend's result page. Replaces an earlier attempt that is not finished. The card"
                    + " is neither stored nor logged. Every attempt needs a new Idempotency-Key.")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(
            responseCode = "400",
            description =
                    "VALIDATION_FAILED (CARD_NUMBER_INVALID, CARD_EXPIRED, CARD_CVC_INVALID," + " CARD_HOLDER_INVALID)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description = "ORDER_NOT_PAYABLE (not waiting for a payment, or its time is over), PAYMENT_IN_PROGRESS (the"
                    + " result of another attempt is open), PAYMENT_ALREADY_STARTED (with this Idempotency-Key, or"
                    + " another attempt has replaced this one)")
    @ApiResponse(responseCode = "422", description = "PAYMENT_CARD_REJECTED (see payment.lastFailure of the order)")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @ApiResponse(responseCode = "502", description = "PAYMENT_PROVIDER_UNAVAILABLE (nothing was charged)")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    StartPaymentResponse startPayment(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Parameter(description = "A new uuid for every attempt") @RequestHeader("Idempotency-Key")
                    UUID idempotencyKey,
            @Valid @RequestBody StartPaymentRequest request,
            HttpServletRequest http) {
        // The access token's subject is the user id (identity spec F1 §7).
        UUID userId = UUID.fromString(principal.getSubject());
        rateLimits.start(userId);
        return new StartPaymentResponse(
                payments.start(request.toCommand(userId, number, idempotencyKey, ClientAddress.of(http))));
    }
}
