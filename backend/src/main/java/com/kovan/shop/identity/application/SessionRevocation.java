package com.kovan.shop.identity.application;

import com.kovan.shop.identity.infrastructure.RefreshTokenRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Ends every session of a user: logout everywhere, password reset, and (work package 1.5) password change, which then
 * keeps its own session. Runs inside the caller's transaction.
 */
@Component
class SessionRevocation {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    SessionRevocation(UserRepository users, RefreshTokenRepository refreshTokens, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    /**
     * Takes the user row lock first (see {@link UserRepository#lockById}; a no-op if the caller already holds it), so a
     * rotation in flight either commits before and is revoked here, or waits and then finds its token revoked.
     *
     * <p>Flushes pending changes and clears the persistence context (the bulk update): entities loaded before are
     * detached afterwards.
     *
     * @return how many active refresh tokens were revoked
     */
    int revokeAll(UUID userId) {
        users.lockById(userId);
        return refreshTokens.revokeAllOfUser(userId, clock.instant());
    }
}
