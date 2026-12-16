package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.domain.AccessTokenClaims;
import com.kovan.shop.identity.api.dto.AccountDeletionRequest;
import com.kovan.shop.identity.api.dto.ChangePasswordRequest;
import com.kovan.shop.identity.api.dto.ProfileResponse;
import com.kovan.shop.identity.api.dto.UpdateProfileRequest;
import com.kovan.shop.identity.application.AccountService;
import com.kovan.shop.identity.application.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The current user's account (spec §6). Every endpoint needs an access token. A deleted account gets 401
 * AUTH_UNAUTHENTICATED and a banned one 403 AUTH_ACCOUNT_DISABLED, even while its access token is still valid.
 */
@RestController
@RequestMapping(MeController.PATH)
@Tag(name = "me")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
class MeController {

    static final String PATH = "/api/v1/me";

    private final ProfileService profiles;
    private final AccountService accounts;
    private final AuthRateLimits rateLimits;

    MeController(ProfileService profiles, AccountService accounts, AuthRateLimits rateLimits) {
        this.profiles = profiles;
        this.accounts = accounts;
        this.rateLimits = rateLimits;
    }

    @Operation(summary = "Get the profile", description = "With roles and permissions.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @GetMapping
    ProfileResponse profile(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        return ProfileResponse.of(profiles.get(userId(principal)));
    }

    @Operation(
            summary = "Change the profile",
            description = "Absent or null fields stay as they are; phone \"\" clears the phone. Giving or withdrawing"
                    + " the commercial message consent is recorded with time and IP.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PatchMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ProfileResponse updateProfile(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody UpdateProfileRequest request,
            HttpServletRequest http) {
        UUID userId = userId(principal);
        rateLimits.profileUpdate(userId);
        return ProfileResponse.of(profiles.update(userId, request.toUpdate(), Clients.of(http)));
    }

    @Operation(
            summary = "Change the password",
            description = "Ends every other session; this one stays. Mails \"your password was changed\".")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(
            responseCode = "400",
            description = "AUTH_CURRENT_PASSWORD_INCORRECT, VALIDATION_FAILED (new password breaks the policy)")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/change-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = userId(principal);
        rateLimits.changePassword(userId);
        accounts.changePassword(userId, sessionId(principal), request.currentPassword(), request.newPassword());
    }

    @Operation(
            summary = "Delete the account",
            description = "Anonymises the account and deletes its addresses and sessions. Sends a Set-Cookie that"
                    + " clears the refresh_token cookie; cross-origin, a browser only applies it to credentialed"
                    + " requests, so the frontend also calls POST /auth/logout.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "400", description = "AUTH_CURRENT_PASSWORD_INCORRECT, VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "409", description = "ACCOUNT_LAST_ADMIN, PAYMENT_IN_PROGRESS (an order is being paid)")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/deletion", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> deleteAccount(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody AccountDeletionRequest request) {
        UUID userId = userId(principal);
        rateLimits.deletion(userId);
        accounts.delete(userId, request.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.clear())
                .build();
    }

    static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }

    /** The refresh token family of the access token; null if the claim is missing or malformed. */
    private static UUID sessionId(Jwt principal) {
        String sid = principal.getClaimAsString(AccessTokenClaims.SESSION);
        if (sid == null) {
            return null;
        }
        try {
            return UUID.fromString(sid);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
