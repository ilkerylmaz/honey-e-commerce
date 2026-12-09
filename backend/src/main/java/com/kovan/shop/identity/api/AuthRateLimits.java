package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.ratelimit.ClientAddressKey;
import com.kovan.shop.common.api.ratelimit.RateLimitPolicy;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import com.kovan.shop.identity.application.IdentityProperties;
import com.kovan.shop.identity.application.IdentityProperties.Limit;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The rate limits of the auth and account endpoints (spec §6.3), from {@code app.identity.rate-limits}. Each method
 * takes one request from its bucket or fails with 429 RATE_LIMITED and {@code Retry-After}. Controllers call them
 * before any business logic.
 *
 * <p>The IP is the direct peer address; trusting X-Forwarded-For waits for the deploy decision (spec §6.3). IPv6
 * addresses are limited per /64 network ({@link ClientAddressKey}).
 */
@Component
class AuthRateLimits {

    private final RateLimiter limiter;
    private final RateLimitPolicy loginPerIp;
    private final RateLimitPolicy registerPerIp;
    private final RateLimitPolicy forgotPasswordPerIp;
    private final RateLimitPolicy forgotPasswordPerEmail;
    private final RateLimitPolicy resendVerificationPerUser;
    private final RateLimitPolicy refreshPerIp;
    private final RateLimitPolicy verifyEmailPerIp;
    private final RateLimitPolicy resetPasswordPerIp;
    private final RateLimitPolicy changePasswordPerUser;
    private final RateLimitPolicy deletionPerUser;
    private final RateLimitPolicy profileUpdatePerUser;
    private final RateLimitPolicy logoutPerIp;
    private final RateLimitPolicy logoutAllPerIp;

    AuthRateLimits(RateLimiter limiter, IdentityProperties properties) {
        this.limiter = limiter;
        IdentityProperties.RateLimits limits = properties.rateLimits();
        this.loginPerIp = policy("login-ip", limits.loginPerIp());
        this.registerPerIp = policy("register-ip", limits.registerPerIp());
        this.forgotPasswordPerIp = policy("forgot-password-ip", limits.forgotPasswordPerIp());
        this.forgotPasswordPerEmail = policy("forgot-password-email", limits.forgotPasswordPerEmail());
        this.resendVerificationPerUser = policy("resend-verification-user", limits.resendVerificationPerUser());
        this.refreshPerIp = policy("refresh-ip", limits.refreshPerIp());
        this.verifyEmailPerIp = policy("verify-email-ip", limits.verifyEmailPerIp());
        this.resetPasswordPerIp = policy("reset-password-ip", limits.resetPasswordPerIp());
        this.changePasswordPerUser = policy("change-password-user", limits.changePasswordPerUser());
        this.deletionPerUser = policy("deletion-user", limits.deletionPerUser());
        this.profileUpdatePerUser = policy("profile-update-user", limits.profileUpdatePerUser());
        this.logoutPerIp = policy("logout-ip", limits.logoutPerIp());
        this.logoutAllPerIp = policy("logout-all-ip", limits.logoutAllPerIp());
    }

    void login(String ip) {
        limiter.consume(loginPerIp, ClientAddressKey.of(ip));
    }

    void register(String ip) {
        limiter.consume(registerPerIp, ClientAddressKey.of(ip));
    }

    /** Both limits: per IP, then per (normalised) e-mail, whichever IP the requests come from. */
    void forgotPassword(String ip, String email) {
        limiter.consume(forgotPasswordPerIp, ClientAddressKey.of(ip));
        limiter.consume(forgotPasswordPerEmail, email);
    }

    void resendVerification(UUID userId) {
        limiter.consume(resendVerificationPerUser, userId.toString());
    }

    void refresh(String ip) {
        limiter.consume(refreshPerIp, ClientAddressKey.of(ip));
    }

    void verifyEmail(String ip) {
        limiter.consume(verifyEmailPerIp, ClientAddressKey.of(ip));
    }

    void resetPassword(String ip) {
        limiter.consume(resetPasswordPerIp, ClientAddressKey.of(ip));
    }

    void logout(String ip) {
        limiter.consume(logoutPerIp, ClientAddressKey.of(ip));
    }

    void logoutAll(String ip) {
        limiter.consume(logoutAllPerIp, ClientAddressKey.of(ip));
    }

    /** POST /me/change-password. */
    void changePassword(UUID userId) {
        limiter.consume(changePasswordPerUser, userId.toString());
    }

    /** PATCH /me. Each change of the commercial message consent writes a consent row. */
    void profileUpdate(UUID userId) {
        limiter.consume(profileUpdatePerUser, userId.toString());
    }

    /** POST /me/deletion. */
    void deletion(UUID userId) {
        limiter.consume(deletionPerUser, userId.toString());
    }

    private static RateLimitPolicy policy(String name, Limit limit) {
        return new RateLimitPolicy(name, limit.capacity(), limit.period());
    }
}
