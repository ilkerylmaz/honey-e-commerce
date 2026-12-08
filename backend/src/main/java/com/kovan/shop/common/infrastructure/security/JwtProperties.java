package com.kovan.shop.common.infrastructure.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access token settings (ADR-0003, spec §5).
 *
 * @param privateKey PKCS#8 PEM of the RSA signing key ({@code JWT_PRIVATE_KEY})
 * @param publicKey X.509 PEM of the matching public key ({@code JWT_PUBLIC_KEY})
 * @param allowEphemeralKeys when both keys are missing, generate a throwaway pair instead of failing. Only the local and
 *     test profiles set it; sessions are lost on restart.
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(
        String privateKey, String publicKey, String issuer, Duration accessTokenTtl, boolean allowEphemeralKeys) {}
