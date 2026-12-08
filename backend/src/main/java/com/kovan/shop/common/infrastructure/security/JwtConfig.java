package com.kovan.shop.common.infrastructure.security;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.StringUtils;

/** RS256 signing and verification of access tokens with keys from JWT_PRIVATE_KEY / JWT_PUBLIC_KEY (spec §5). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    JwtKeys jwtKeys(JwtProperties properties, Environment environment) {
        boolean hasPrivate = StringUtils.hasText(properties.privateKey());
        boolean hasPublic = StringUtils.hasText(properties.publicKey());
        // dev and prod never get ephemeral keys, whatever the flag says (e.g. a stray test config on the classpath).
        boolean ephemeralAllowed = properties.allowEphemeralKeys() && !environment.matchesProfiles("dev | prod");
        if (!hasPrivate && !hasPublic && ephemeralAllowed) {
            log.warn("JWT_PRIVATE_KEY and JWT_PUBLIC_KEY are not set: using an ephemeral key pair."
                    + " Sessions end when the application restarts.");
            return JwtKeys.generate();
        }
        if (!hasPrivate || !hasPublic) {
            throw new IllegalStateException("JWT_PRIVATE_KEY and JWT_PUBLIC_KEY must both be set (PEM, RSA)");
        }
        return JwtKeys.parse(properties.privateKey(), properties.publicKey());
    }

    @Bean
    JwtEncoder jwtEncoder(JwtKeys keys) {
        return NimbusJwtEncoder.withKeyPair(keys.publicKey(), keys.privateKey()).build();
    }

    @Bean
    JwtDecoder jwtDecoder(JwtKeys keys, JwtProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setClock(clock);
        // Explicit, so a changed library default cannot let tokens without exp live forever.
        timestamps.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(properties.issuer())));
        return decoder;
    }

    /** The RSA key pair. Not a {@link KeyPair} bean, so that nothing else can pick it up by type. */
    public record JwtKeys(RSAPublicKey publicKey, RSAPrivateKey privateKey) {

        /** NIST SP 800-57: RSA below 2048 bits is not acceptable for signatures. */
        static final int MIN_KEY_BITS = 2048;

        static JwtKeys generate() {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(MIN_KEY_BITS);
                KeyPair pair = generator.generateKeyPair();
                return new JwtKeys((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException(ex);
            }
        }

        static JwtKeys parse(String privatePem, String publicPem) {
            RSAPrivateKey privateKey;
            RSAPublicKey publicKey;
            try {
                privateKey = RsaKeyConverters.pkcs8().convert(pem(privatePem));
            } catch (RuntimeException ex) {
                // The message of the cause could echo key material: drop it.
                throw new IllegalStateException("JWT_PRIVATE_KEY is not a PKCS#8 PEM RSA private key");
            }
            try {
                publicKey = RsaKeyConverters.x509().convert(pem(publicPem));
            } catch (RuntimeException ex) {
                throw new IllegalStateException("JWT_PUBLIC_KEY is not an X.509 PEM RSA public key", ex);
            }
            if (privateKey instanceof RSAPrivateCrtKey crt
                    && !(crt.getModulus().equals(publicKey.getModulus())
                            && crt.getPublicExponent().equals(publicKey.getPublicExponent()))) {
                throw new IllegalStateException("JWT_PUBLIC_KEY does not belong to JWT_PRIVATE_KEY");
            }
            if (publicKey.getModulus().bitLength() < MIN_KEY_BITS
                    || privateKey.getModulus().bitLength() < MIN_KEY_BITS) {
                throw new IllegalStateException("JWT keys must be RSA keys of at least " + MIN_KEY_BITS + " bits");
            }
            return new JwtKeys(publicKey, privateKey);
        }

        /** Accepts real line breaks as well as literal "\n" (handy in single-line environment variables). */
        private static InputStream pem(String value) {
            String normalized = value.strip().replace("\\n", "\n");
            return new ByteArrayInputStream(normalized.getBytes(StandardCharsets.US_ASCII));
        }
    }
}
