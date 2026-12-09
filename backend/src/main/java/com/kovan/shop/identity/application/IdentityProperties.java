package com.kovan.shop.identity.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Checked at startup: a missing or too long value stops the application.
 *
 * @param refreshTokenTtl lifetime of a refresh token and its cookie; every rotation starts it again, up to the session
 *     cap
 * @param sessionMaxAge absolute lifetime of a session (refresh token family) from login, however often it is rotated
 * @param emailVerificationTtl how long an e-mail verification link is valid (spec §3: 24 hours)
 * @param passwordResetTtl how long a password reset link is valid (spec §3: 1 hour)
 * @param legal versions of the legal documents the user accepts at registration, stored with each consent
 * @param lockout login lockout after failed attempts (spec §6.1)
 * @param rateLimits request limits of the auth endpoints (spec §6.3)
 * @param bootstrapAdmin the first admin account; null or both values empty means none (spec §6.1 "İlk admin")
 */
@ConfigurationProperties("app.identity")
@Validated
public record IdentityProperties(
        @NotNull Duration refreshTokenTtl,
        @NotNull Duration sessionMaxAge,
        @NotNull Duration emailVerificationTtl,
        @NotNull Duration passwordResetTtl,
        @NotNull @Valid Legal legal,
        @NotNull @Valid Lockout lockout,
        @NotNull @Valid RateLimits rateLimits,
        BootstrapAdmin bootstrapAdmin) {

    public IdentityProperties {
        if (bootstrapAdmin == null) {
            bootstrapAdmin = new BootstrapAdmin(null, null);
        }
    }

    /** Each version fits user_consents.document_version (varchar(20)). */
    public record Legal(
            @NotBlank @Size(max = 20) String membershipAgreementVersion,
            @NotBlank @Size(max = 20) String privacyNoticeVersion,
            @NotBlank @Size(max = 20) String commercialMessageVersion) {}

    /**
     * @param maxAttempts the failed login that locks, counted per e-mail
     * @param duration how long a lock lasts; also the window in which failures count together
     * @param notifyInterval at most one lock mail per account in this interval
     */
    public record Lockout(
            @Positive int maxAttempts,
            @NotNull Duration duration,
            @NotNull Duration notifyInterval) {}

    /** At most {@code capacity} requests per {@code period}. */
    public record Limit(@Positive int capacity, @NotNull Duration period) {}

    /**
     * Each limit is keyed as named: per client IP, per e-mail or per user. {@code changePassword} and {@code deletion}
     * are used by the endpoints of work package 1.5.
     */
    public record RateLimits(
            @NotNull @Valid Limit loginPerIp,
            @NotNull @Valid Limit registerPerIp,
            @NotNull @Valid Limit forgotPasswordPerIp,
            @NotNull @Valid Limit forgotPasswordPerEmail,
            @NotNull @Valid Limit resendVerificationPerUser,
            @NotNull @Valid Limit refreshPerIp,
            @NotNull @Valid Limit verifyEmailPerIp,
            @NotNull @Valid Limit resetPasswordPerIp,
            @NotNull @Valid Limit changePasswordPerUser,
            @NotNull @Valid Limit deletionPerUser,
            @NotNull @Valid Limit logoutPerIp,
            @NotNull @Valid Limit logoutAllPerIp) {}

    /**
     * Read from BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD; checked by BootstrapAdminInitializer at startup.
     * Blank values count as absent.
     */
    public record BootstrapAdmin(String email, String password) {

        boolean isConfigured() {
            return isSet(email) || isSet(password);
        }

        static boolean isSet(String value) {
            return value != null && !value.isBlank();
        }

        /** Never prints the password, nor the address. */
        @Override
        public String toString() {
            return "BootstrapAdmin[values omitted]";
        }
    }
}
