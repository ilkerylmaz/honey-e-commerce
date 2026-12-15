package com.kovan.shop.cart.api;

import com.kovan.shop.cart.api.dto.FavoriteListParams;
import com.kovan.shop.cart.api.dto.FavoriteProductResponse;
import com.kovan.shop.cart.application.FavoriteService;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The caller's favorite products (spec F3 §5). */
@RestController
@RequestMapping(FavoriteController.PATH)
@Tag(name = "favorites")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class FavoriteController {

    static final String PATH = "/api/v1/me/favorites";

    private final FavoriteService favorites;

    FavoriteController(FavoriteService favorites) {
        this.favorites = favorites;
    }

    @Operation(
            summary = "List the favorite products",
            description = "Newest first. Products that are not on sale are left out, but stay favorites.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED (size outside 1-48, negative page)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @GetMapping
    PageResponse<FavoriteProductResponse> listFavorites(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @ParameterObject @Valid FavoriteListParams params) {
        return PageResponse.of(
                favorites.list(Customer.userId(principal), params.pageOrDefault(), params.sizeOrDefault()),
                FavoriteProductResponse::of);
    }

    @Operation(
            summary = "List the ids of the favorite products",
            description = "All of them (at most 200), also those not on sale. Newest first.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @GetMapping("/ids")
    List<UUID> listFavoriteIds(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        return favorites.productIds(Customer.userId(principal));
    }

    @Operation(summary = "Add a favorite", description = "Also fine if it is one already.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND (unknown or not on sale)")
    @ApiResponse(responseCode = "409", description = "FAVORITE_LIMIT_REACHED")
    @PutMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addFavorite(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID productId) {
        favorites.add(Customer.userId(principal), productId);
    }

    @Operation(summary = "Remove a favorite", description = "Also fine if it is none.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeFavorite(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, @PathVariable UUID productId) {
        favorites.remove(Customer.userId(principal), productId);
    }
}
