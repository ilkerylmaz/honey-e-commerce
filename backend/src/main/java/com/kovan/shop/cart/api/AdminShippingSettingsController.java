package com.kovan.shop.cart.api;

import com.kovan.shop.cart.api.dto.ShippingResponse;
import com.kovan.shop.cart.api.dto.ShippingSettingsRequest;
import com.kovan.shop.cart.application.ShippingSettingsService;
import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.domain.Permissions;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What shipping costs, for admins (spec F5 §5.7). */
@RestController
@RequestMapping("/api/v1/admin/settings/shipping")
@PreAuthorize("hasAuthority('" + Permissions.SETTINGS_WRITE + "')")
@Tag(name = "admin-settings")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class AdminShippingSettingsController {

    private final ShippingSettingsService settings;

    AdminShippingSettingsController(ShippingSettingsService settings) {
        this.settings = settings;
    }

    @Operation(summary = "Get the shipping settings")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCESS_DENIED")
    @GetMapping
    ShippingResponse adminGetShippingSettings() {
        return ShippingResponse.of(settings.get());
    }

    @Operation(
            summary = "Change the shipping settings",
            description =
                    "Applies at once to every cart and checkout. Orders keep the fee they were placed with. Of two"
                            + " admins the last one wins.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "400",
            description = "VALIDATION_FAILED (missing: NotNull; negative: DecimalMin; above 99999.99 or more than two"
                    + " decimals: Digits)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(
            responseCode = "403",
            description = "AUTH_ACCESS_DENIED, AUTH_ACCOUNT_DISABLED (banned since the token was issued)")
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ShippingResponse adminChangeShippingSettings(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ShippingSettingsRequest request) {
        // The access token's subject is the user id (identity spec F1 §7).
        UUID admin = UUID.fromString(principal.getSubject());
        return ShippingResponse.of(settings.change(admin, request.toRule()));
    }
}
