package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.security.SecurityConfig;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.api.dto.AccessTokenResponse;
import com.kovan.shop.identity.api.dto.LoginRequest;
import com.kovan.shop.identity.api.dto.RegisterRequest;
import com.kovan.shop.identity.application.AuthService;
import com.kovan.shop.identity.application.ClientInfo;
import com.kovan.shop.identity.application.IssuedTokens;
import com.kovan.shop.identity.application.RegisterCommand;
import com.kovan.shop.identity.application.RegistrationService;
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
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration and sessions (spec §6). Every POST here needs {@code X-Requested-With: XMLHttpRequest}, otherwise 403
 * AUTH_CSRF_CHECK_FAILED.
 */
@RestController
@RequestMapping(SecurityConfig.AUTH_PATH)
@Tag(name = "auth")
class AuthController {

    private final RegistrationService registration;
    private final AuthService auth;

    AuthController(RegistrationService registration, AuthService auth) {
        this.registration = registration;
        this.auth = auth;
    }

    @Operation(
            summary = "Register a new account",
            description = "Always 202 for a valid form, whether or not the e-mail is already registered.")
    @ApiResponse(responseCode = "202", description = "Accepted")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        registration.register(
                new RegisterCommand(
                        request.email(),
                        request.password(),
                        request.firstName(),
                        request.lastName(),
                        request.wantsCommercialMessages()),
                client(http));
    }

    @Operation(summary = "Log in", description = "Starts a session and sets the refresh_token cookie.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_INVALID_CREDENTIALS")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return withTokens(auth.login(request.email(), request.password(), client(http)));
    }

    @Operation(
            summary = "Renew the access token",
            description = "Rotates the refresh_token cookie. On 401 the cookie is cleared.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_REFRESH_INVALID")
    @PostMapping("/refresh")
    ResponseEntity<AccessTokenResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false)
                    String refreshToken,
            HttpServletRequest http) {
        return auth.refresh(refreshToken, client(http))
                .map(AuthController::withTokens)
                .orElseThrow(() -> new DomainException(
                        ErrorCodes.AUTH_REFRESH_INVALID, HttpStatus.UNAUTHORIZED, clearCookieHeaders()));
    }

    @Operation(summary = "Log out", description = "Ends the session of the refresh_token cookie, if any.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false)
                    String refreshToken) {
        auth.logout(refreshToken);
        return ResponseEntity.noContent().headers(clearCookieHeaders()).build();
    }

    @Operation(summary = "Log out on every device", description = "Ends every session of the current user.")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        auth.logoutEverywhere(UUID.fromString(principal.getSubject()));
        return ResponseEntity.noContent().headers(clearCookieHeaders()).build();
    }

    private static ResponseEntity<AccessTokenResponse> withTokens(IssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        RefreshTokenCookie.issue(tokens.refreshToken(), tokens.refreshTokenTtl()))
                .body(new AccessTokenResponse(
                        tokens.accessToken(), tokens.accessTokenTtl().toSeconds()));
    }

    private static HttpHeaders clearCookieHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, RefreshTokenCookie.clear());
        return headers;
    }

    private static ClientInfo client(HttpServletRequest request) {
        return new ClientInfo(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }
}
