package com.kovan.shop.identity.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
 */
@ConfigurationProperties("app.identity")
@Validated
public record IdentityProperties(
        @NotNull Duration refreshTokenTtl,
        @NotNull Duration sessionMaxAge,
        @NotNull Duration emailVerificationTtl,
        @NotNull Duration passwordResetTtl,
        @NotNull @Valid Legal legal) {

    /** Each version fits user_consents.document_version (varchar(20)). */
    public record Legal(
            @NotBlank @Size(max = 20) String membershipAgreementVersion,
            @NotBlank @Size(max = 20) String privacyNoticeVersion,
            @NotBlank @Size(max = 20) String commercialMessageVersion) {}
}
