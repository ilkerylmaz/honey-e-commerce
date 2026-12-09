package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.OpenApiConfig;
import com.kovan.shop.common.api.security.SecurityConfig;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.api.dto.AccessTokenResponse;
import com.kovan.shop.identity.api.dto.ForgotPasswordRequest;
import com.kovan.shop.identity.api.dto.LoginRequest;
import com.kovan.shop.identity.api.dto.RegisterRequest;
import com.kovan.shop.identity.api.dto.ResetPasswordRequest;
import com.kovan.shop.identity.api.dto.VerifyEmailRequest;
import com.kovan.shop.identity.application.AuthService;
import com.kovan.shop.identity.application.ClientInfo;
import com.kovan.shop.identity.application.EmailVerificationService;
import com.kovan.shop.identity.application.IssuedTokens;
import com.kovan.shop.identity.application.PasswordResetService;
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
 * Registration, e-mail verification, password reset and sessions (spec §6). Every POST here needs {@code X-Requested-With: XMLHttpRequest}, otherwise 403
 * AUTH_CSRF_CHECK_FAILED.
 */
@RestController
@RequestMapping(SecurityConfig.AUTH_PATH)
@Tag(name = "auth")
class AuthController {

    private final RegistrationService registration;
    private final AuthService auth;
    private final EmailVerificationService emailVerification;
    private final PasswordResetService passwordReset;
    private final AuthRateLimits rateLimits;

    AuthController(
            RegistrationService registration,
            AuthService auth,
            EmailVerificationService emailVerification,
            PasswordResetService passwordReset,
            AuthRateLimits rateLimits) {
        this.registration = registration;
        this.auth = auth;
        this.emailVerification = emailVerification;
        this.passwordReset = passwordReset;
        this.rateLimits = rateLimits;
    }

    @Operation(
            summary = "Register a new account",
            description = "Always 202 for a valid form, whether or not the e-mail is already registered.")
    @ApiResponse(responseCode = "202", description = "Accepted")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        rateLimits.register(client(http).ip());
        registration.register(
                new RegisterCommand(
                        request.email(),
                        request.password(),
                        request.firstName(),
                        request.lastName(),
                        request.wantsCommercialMessages()),
                client(http));
    }

    @Operation(
            summary = "Verify the e-mail address",
            description = "Consumes the token of the verification link if the account's password is right; the account"
                    + " becomes active. A wrong password leaves the link usable.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(
            responseCode = "400",
            description = "AUTH_TOKEN_INVALID (invalid, used or expired token, or wrong password), VALIDATION_FAILED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/verify-email", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyEmail(@Valid @RequestBody VerifyEmailRequest request, HttpServletRequest http) {
        rateLimits.verifyEmail(client(http).ip());
        emailVerification.verify(request.token(), request.password());
    }

    @Operation(summary = "Send the verification e-mail again", description = "Earlier verification links stop working.")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @ApiResponse(responseCode = "202", description = "Accepted")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(responseCode = "409", description = "AUTH_EMAIL_ALREADY_VERIFIED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resendVerification(@Parameter(hidden = true) @AuthenticationPrincipal Jwt principal) {
        UUID userId = UUID.fromString(principal.getSubject());
        rateLimits.resendVerification(userId);
        emailVerification.resend(userId);
    }

    @Operation(
            summary = "Request a password reset link",
            description = "Always 202 for a valid form, whether or not a mail is sent.")
    @ApiResponse(responseCode = "202", description = "Accepted")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/forgot-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
        rateLimits.forgotPassword(client(http).ip(), request.email());
        passwordReset.requestReset(request.email());
    }

    @Operation(summary = "Set a new password with a reset link", description = "Ends every session of the account.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "400", description = "AUTH_TOKEN_INVALID (invalid, used or expired), VALIDATION_FAILED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/reset-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        rateLimits.resetPassword(client(http).ip());
        passwordReset.reset(request.token(), request.newPassword());
    }

    @Operation(summary = "Log in", description = "Starts a session and sets the refresh_token cookie.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED")
    @ApiResponse(responseCode = "401", description = "AUTH_INVALID_CREDENTIALS")
    @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_DISABLED")
    @ApiResponse(
            responseCode = "429",
            description = "AUTH_TOO_MANY_ATTEMPTS (this e-mail is locked) or RATE_LIMITED, with Retry-After")
    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimits.login(client(http).ip());
        return withTokens(auth.login(request.email(), request.password(), client(http)));
    }

    @Operation(
            summary = "Renew the access token",
            description = "Rotates the refresh_token cookie. On 401 the cookie is cleared.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "AUTH_REFRESH_INVALID")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping("/refresh")
    ResponseEntity<AccessTokenResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false)
                    String refreshToken,
            HttpServletRequest http) {
        rateLimits.refresh(client(http).ip());
        return auth.refresh(refreshToken, client(http))
                .map(AuthController::withTokens)
                .orElseThrow(() -> new DomainException(
                        ErrorCodes.AUTH_REFRESH_INVALID, HttpStatus.UNAUTHORIZED, clearCookieHeaders()));
    }

    @Operation(summary = "Log out", description = "Ends the session of the refresh_token cookie, if any.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false)
                    String refreshToken,
            HttpServletRequest http) {
        rateLimits.logout(client(http).ip());
        auth.logout(refreshToken);
        return ResponseEntity.noContent().headers(clearCookieHeaders()).build();
    }

    @Operation(summary = "Log out on every device", description = "Ends every session of the current user.")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "AUTH_UNAUTHENTICATED")
    @ApiResponse(responseCode = "429", description = "RATE_LIMITED, with Retry-After")
    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt principal, HttpServletRequest http) {
        rateLimits.logoutAll(client(http).ip());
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
