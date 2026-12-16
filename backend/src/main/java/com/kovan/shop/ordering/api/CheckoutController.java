package com.kovan.shop.ordering.api;

import com.kovan.shop.common.api.ClientAddress;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.ordering.api.dto.CheckoutRequest;
import com.kovan.shop.ordering.api.dto.OrderResponse;
import com.kovan.shop.ordering.application.CheckoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Turns the caller's cart into an order (spec F4 §5.1). */
@RestController
@RequestMapping("/api/v1/checkout")
@Tag(name = "orders")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class CheckoutController {

    private final CheckoutService checkout;
    private final OrderingRateLimits rateLimits;

    CheckoutController(CheckoutService checkout, OrderingRateLimits rateLimits) {
        this.checkout = checkout;
        this.rateLimits = rateLimits;
    }

    @Operation(
            summary = "Place an order",
            description = "Orders what can be bought of the cart and reserves it until reservedUntil. The cart stays as"
                    + " it is until the order is paid. Replaces an unpaid order. The same request with the same"
                    + " Idempotency-Key answers with the same order; after an error the key can be used again.")
    @ApiResponse(responseCode = "201", description = "Created, with Location")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (an address that is not the caller's: ADDRESS_NOT_FOUND)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(
            responseCode = "409",
            description = "CHECKOUT_EMAIL_NOT_VERIFIED, CHECKOUT_CART_EMPTY, CHECKOUT_TOTAL_CHANGED (the cart costs"
                    + " something else than expectedTotal), CART_ITEM_OUT_OF_STOCK, PAYMENT_IN_PROGRESS (the unpaid"
                    + " order is being paid)")
    @ApiResponse(responseCode = "422", description = "IDEMPOTENCY_KEY_REUSED (with another request)")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<OrderResponse> checkout(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Parameter(description = "A new uuid for every order") @RequestHeader("Idempotency-Key")
                    UUID idempotencyKey,
            @Valid @RequestBody CheckoutRequest request,
            HttpServletRequest http) {
        UUID userId = Customer.userId(principal);
        rateLimits.checkout(userId);
        OrderResponse order =
                OrderResponse.of(checkout.place(request.toCommand(userId, idempotencyKey, ClientAddress.of(http))));
        return ResponseEntity.created(URI.create(OrderController.PATH + "/" + order.number()))
                .body(order);
    }
}
