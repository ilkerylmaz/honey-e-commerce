package com.kovan.shop.ordering.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.ordering.api.dto.AdminOrderListParams;
import com.kovan.shop.ordering.api.dto.AdminOrderResponse;
import com.kovan.shop.ordering.api.dto.AdminOrderSummaryResponse;
import com.kovan.shop.ordering.api.dto.ShipmentRequest;
import com.kovan.shop.ordering.application.AdminOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Every customer's orders, for admins (spec F5 §5.1, §5.2). */
@RestController
@RequestMapping(AdminOrderController.PATH)
@PreAuthorize("hasAuthority('" + Permissions.ORDER_MANAGE + "')")
@Tag(name = "admin-orders")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminOrderController {

    static final String PATH = "/api/v1/admin/orders";

    private static final String DENIED =
            "AUTH_ACCESS_DENIED, AUTH_ACCOUNT_DISABLED (banned since the token was issued)";

    private final AdminOrderService orders;

    AdminOrderController(AdminOrderService orders) {
        this.orders = orders;
    }

    @Operation(
            summary = "List all orders",
            description = "Newest first. Orders that were closed without a payment only come if their status is asked"
                    + " for.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    PageResponse<AdminOrderSummaryResponse> adminListOrders(@ParameterObject @Valid AdminOrderListParams params) {
        return PageResponse.of(
                orders.list(params.toFilter(), params.pageOrDefault(), params.sizeOrDefault()),
                AdminOrderSummaryResponse::of);
    }

    @Operation(summary = "Get any order", description = "With its customer, history and accepted legal texts.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @GetMapping("/{number}")
    AdminOrderResponse adminGetOrder(@PathVariable String number) {
        return AdminOrderResponse.of(orders.get(number));
    }

    @Operation(summary = "Start to prepare a paid order")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "ORDER_INVALID_TRANSITION (not PAID), REFUND_IN_PROGRESS")
    @PostMapping("/{number}/preparation")
    AdminOrderResponse adminPrepareOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable String number) {
        return AdminOrderResponse.of(orders.prepare(admin(principal), number));
    }

    @Operation(summary = "Hand a prepared order to the carrier", description = "The customer gets an e-mail.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (SHIPMENT_INVALID_CHARACTERS)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "ORDER_INVALID_TRANSITION (not PREPARING), REFUND_IN_PROGRESS")
    @PostMapping(path = "/{number}/shipment", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminOrderResponse adminShipOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Valid @RequestBody ShipmentRequest request) {
        return AdminOrderResponse.of(orders.ship(admin(principal), number, request.toShipment()));
    }

    @Operation(
            summary = "Correct the carrier and the tracking number",
            description = "Replaces both, also with nothing. The customer gets no new e-mail.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (SHIPMENT_INVALID_CHARACTERS)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "ORDER_INVALID_TRANSITION (not SHIPPED)")
    @PutMapping(path = "/{number}/shipment", consumes = MediaType.APPLICATION_JSON_VALUE)
    AdminOrderResponse adminCorrectShipment(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable String number,
            @Valid @RequestBody ShipmentRequest request) {
        return AdminOrderResponse.of(orders.correctShipment(admin(principal), number, request.toShipment()));
    }

    @Operation(summary = "Mark a shipped order as delivered", description = "The customer gets an e-mail.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = DENIED)
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "ORDER_INVALID_TRANSITION (not SHIPPED)")
    @PostMapping("/{number}/delivery")
    AdminOrderResponse adminDeliverOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable String number) {
        return AdminOrderResponse.of(orders.deliver(admin(principal), number));
    }

    /** The access token's subject is the user id (identity spec F1 §7). */
    private static UUID admin(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
