package com.kovan.shop.cart.api;

import com.kovan.shop.cart.api.dto.CartItemRequest;
import com.kovan.shop.cart.api.dto.CartMergeRequest;
import com.kovan.shop.cart.api.dto.CartPreviewRequest;
import com.kovan.shop.cart.api.dto.CartQuantityRequest;
import com.kovan.shop.cart.api.dto.CartResponse;
import com.kovan.shop.cart.application.CartService;
import com.kovan.shop.common.api.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The cart (spec F3 §5). A guest's cart lives in the browser and is only calculated here, without a login; everything
 * else works on the cart of the caller's account. Every answer is the whole cart.
 */
@RestController
@RequestMapping(CartController.PATH)
@Tag(name = "cart")
class CartController {

    static final String PATH = "/api/v1/cart";

    private static final String INVALID =
            "VALIDATION_FAILED (quantity outside 1-10: Min, Max; more than 30 items: Size; a variant twice:"
                    + " CART_DUPLICATE_VARIANT)";

    private final CartService carts;
    private final CartInput input;
    private final CartRateLimits rateLimits;

    CartController(CartService carts, CartInput input, CartRateLimits rateLimits) {
        this.carts = carts;
        this.input = input;
        this.rateLimits = rateLimits;
    }

    @Operation(
            summary = "Calculate a guest cart",
            description = "Returns the corrected lines, for the client to keep, and stores nothing.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = INVALID)
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    CartResponse previewCart(@Valid @RequestBody CartPreviewRequest body, HttpServletRequest request) {
        rateLimits.preview(request.getRemoteAddr());
        return CartResponse.of(carts.preview(input.lines(body.items())));
    }

    @Operation(
            summary = "Get the cart",
            description = "Empty if there is none. Stores the corrections it reports, so each is reported once.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @GetMapping
    CartResponse getCart(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        return CartResponse.of(carts.get(Customer.userId(principal)));
    }

    @Operation(
            summary = "Add to the cart",
            description = "Adds to the quantity if the variant is in the cart already. The result is cut to the limit"
                    + " per line and to the stock, reported as QUANTITY_REDUCED.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = INVALID)
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(
            responseCode = "409",
            description = "CART_ITEM_UNAVAILABLE, CART_ITEM_OUT_OF_STOCK or CART_LINE_LIMIT_REACHED")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @PostMapping(path = "/items", consumes = MediaType.APPLICATION_JSON_VALUE)
    CartResponse addCartItem(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody CartItemRequest body) {
        return CartResponse.of(carts.add(Customer.userId(principal), input.line(body)));
    }

    @Operation(summary = "Set the quantity of a line", description = "Cut to the stock like an addition.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = INVALID)
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (the variant is not in the cart)")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @PutMapping(path = "/items/{variantId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    CartResponse updateCartItem(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID variantId,
            @Valid @RequestBody CartQuantityRequest body) {
        return CartResponse.of(carts.update(Customer.userId(principal), input.line(variantId, body.quantity())));
    }

    @Operation(summary = "Remove a line", description = "Also fine if the variant is not in the cart.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @DeleteMapping("/items/{variantId}")
    CartResponse removeCartItem(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID variantId) {
        return CartResponse.of(carts.remove(Customer.userId(principal), variantId));
    }

    @Operation(
            summary = "Merge a guest cart",
            description = "Adds the guest's quantities to the account's cart. Repeating the last mergeId changes"
                    + " nothing. Guest lines that do not fit are reported as LINE_LIMIT.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = INVALID)
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @PostMapping(path = "/merge", consumes = MediaType.APPLICATION_JSON_VALUE)
    CartResponse mergeCart(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody CartMergeRequest body) {
        return CartResponse.of(carts.merge(Customer.userId(principal), body.mergeId(), input.lines(body.items())));
    }
}
