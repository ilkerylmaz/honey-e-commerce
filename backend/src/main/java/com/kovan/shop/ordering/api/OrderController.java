package com.kovan.shop.ordering.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import com.kovan.shop.ordering.api.dto.OrderListParams;
import com.kovan.shop.ordering.api.dto.OrderResponse;
import com.kovan.shop.ordering.api.dto.OrderSummaryResponse;
import com.kovan.shop.ordering.application.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's orders (spec F4 §5). */
@RestController
@RequestMapping(OrderController.PATH)
@Tag(name = "orders")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class OrderController {

    static final String PATH = "/api/v1/orders";

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @Operation(
            summary = "List the orders",
            description = "Newest first. Orders that were closed without a payment are left out; their own address"
                    + " still shows them.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (size outside 1-50, negative page)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @GetMapping
    PageResponse<OrderSummaryResponse> listOrders(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @ParameterObject @Valid OrderListParams params) {
        return PageResponse.of(
                orders.list(Customer.userId(principal), params.pageOrDefault(), params.sizeOrDefault()),
                OrderSummaryResponse::of);
    }

    @Operation(summary = "Get an order")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @GetMapping("/{number}")
    OrderResponse getOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable String number) {
        return OrderResponse.of(orders.get(Customer.userId(principal), number));
    }

    @Operation(
            summary = "Give up an unpaid order",
            description = "Its stock is for sale again. Also fine if the order is cancelled already.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND")
    @ApiResponse(
            responseCode = "409",
            description = "ORDER_INVALID_TRANSITION (paid or expired), PAYMENT_IN_PROGRESS (being paid)")
    @PostMapping("/{number}/cancel")
    OrderResponse cancelOrder(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable String number) {
        return OrderResponse.of(orders.cancel(Customer.userId(principal), number));
    }
}
