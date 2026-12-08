package com.kovan.shop.identity.application;

import com.kovan.shop.identity.domain.OpaqueToken;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Checks a password against a stored hash, taking about as long when there is no hash to check against. Callers that
 * must not reveal why a request failed (unknown e-mail, invalid link) use {@link #spendCheck} on the path without an
 * account, so that it costs the same bcrypt work as a real check.
 */
@Component
class PasswordVerifier {

    /** bcrypt ignores everything after 72 bytes, and Spring Security's encoder rejects longer input. */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final PasswordEncoder passwordEncoder;

    /** Compared against when there is no account, so that both cases take as long as a real check. */
    private final String dummyPasswordHash;

    PasswordVerifier(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.dummyPasswordHash = passwordEncoder.encode(OpaqueToken.generate());
    }

    boolean matches(String password, String hash) {
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            // Cannot be a valid password (registration rejects it); still spend the time of a check.
            passwordEncoder.matches("x", dummyPasswordHash);
            return false;
        }
        return passwordEncoder.matches(password, hash);
    }

    /** Spends the time of a check without an account; always fails. */
    void spendCheck(String password) {
        matches(password, dummyPasswordHash);
    }
}
