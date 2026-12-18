package com.kovan.shop.payment.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.ordering.RefundPurpose;
import com.kovan.shop.payment.api.dto.AdminOrderPaymentsResponse;
import com.kovan.shop.payment.api.dto.CancelOrderRequest;
import com.kovan.shop.payment.api.dto.RefundOrderRequest;
import com.kovan.shop.payment.api.dto.RefundResponse;
import com.kovan.shop.payment.api.dto.ResolveRefundRequest;
import com.kovan.shop.payment.application.RefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The money of any customer's order, for admins: cancelling and taking back paid orders (spec F5 §5.1, §5.3). */
@RestController
@RequestMapping("/api/v1/admin/orders/{number}")
@PreAuthorize("hasAuthority('" + Permissions.ORDER_MANAGE + "')")
@Tag(name = "admin-payments")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminPaymentController {

    private static final String DENIED =
            "AUTH_ACCESS_DENIED, AUTH_ACCOUNT_DISABLED (banned since the token was issued)";

    private static final String OUTCOME =
            " The answer is 200 whatever the provider said: SUCCEEDED closes the order and"
                    + " the customer gets an e-mail, FAILED leaves everything as it was, and PENDING means that the result is"
                    + " open and the order can not be moved on.";

    private final RefundService refunds;

    AdminPaymentController(RefundService refunds) {
        this.refunds = refunds;
    }

    @Operation(summary = "List the payments and refunds of any order", description = "Both oldest first.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @GetMapping("/payments")
    AdminOrderPaymentsResponse adminGetOrderPayments(@PathVariable String number) {
        return AdminOrderPaymentsResponse.of(refunds.payments(number));
    }

    @Operation(
            summary = "Cancel a paid order that is not shipped yet",
            description = "Gives all the money back, then the stock." + OUTCOME)
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (REASON_INVALID_CHARACTERS)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description = "ORDER_INVALID_TRANSITION (neither PAID nor PREPARING), REFUND_IN_PROGRESS,"
                    + " REFUND_PROVIDER_MISMATCH")
    @PostMapping(path = "/cancellation", consumes = MediaType.APPLICATION_JSON_VALUE)
    RefundResponse adminCancelOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Valid @RequestBody CancelOrderRequest request) {
        return RefundResponse.of(
                refunds.start(admin(principal), number, RefundPurpose.CANCELLATION, request.reason(), true));
    }

    @Operation(
            summary = "Refund a delivered order",
            description = "Gives all the money back, shipping included." + OUTCOME)
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (REASON_INVALID_CHARACTERS)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description = "ORDER_INVALID_TRANSITION (not DELIVERED), REFUND_IN_PROGRESS, REFUND_PROVIDER_MISMATCH")
    @PostMapping(path = "/refund", consumes = MediaType.APPLICATION_JSON_VALUE)
    RefundResponse adminRefundOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Valid @RequestBody RefundOrderRequest request) {
        return RefundResponse.of(
                refunds.start(admin(principal), number, RefundPurpose.RETURN, request.reason(), request.restock()));
    }

    @Operation(
            summary = "Try an open refund again",
            description = "Asks the provider only for what did not surely go back." + OUTCOME)
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description =
                    "REFUND_NOT_OPEN, REFUND_IN_PROGRESS (asked less than a minute ago)," + " REFUND_PROVIDER_MISMATCH")
    @PostMapping("/refund/retry")
    RefundResponse adminRetryRefund(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable String number) {
        return RefundResponse.of(refunds.retry(admin(principal), number));
    }

    @Operation(
            summary = "Say how an open refund ended",
            description = "For what the admin has looked up at the provider. Asks the provider nothing.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description = "REFUND_NOT_OPEN, REFUND_IN_PROGRESS (asked less than a minute ago), REFUND_PARTLY_DONE (only"
                    + " REFUNDED is possible)")
    @PostMapping(path = "/refund/resolution", consumes = MediaType.APPLICATION_JSON_VALUE)
    RefundResponse adminResolveRefund(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Valid @RequestBody ResolveRefundRequest request) {
        return RefundResponse.of(refunds.resolve(
                admin(principal), number, request.outcome() == ResolveRefundRequest.RefundOutcome.REFUNDED));
    }

    /** The access token's subject is the user id (identity spec F1 §7). */
    private static UUID admin(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
