package com.kovan.shop.identity.application;

import com.kovan.shop.identity.domain.OpaqueToken;
import com.kovan.shop.identity.domain.UserToken;
import com.kovan.shop.identity.domain.UserTokenType;
import com.kovan.shop.identity.infrastructure.UserRepository;
import com.kovan.shop.identity.infrastructure.UserTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Single-use tokens of the e-mail links (spec §6.1): 256 random bits, base64url in the link, only the SHA-256 hex hash
 * in the database. The raw token is returned to the caller for the mail and is never stored, logged or put into an
 * event. Both methods must run inside the caller's transaction.
 */
@Component
class EmailTokens {

    private final UserTokenRepository tokens;
    private final UserRepository users;
    private final IdentityProperties properties;
    private final Clock clock;

    EmailTokens(UserTokenRepository tokens, UserRepository users, IdentityProperties properties, Clock clock) {
        this.tokens = tokens;
        this.users = users;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Invalidates the user's unused tokens of this type and issues a new one. Callers that can race with another request
     * for the same user hold its row lock ({@link UserRepository#lockById}), so at most one token stays valid.
     *
     * @return the raw token, for the link only
     */
    String issue(UUID userId, UserTokenType type) {
        Instant now = clock.instant();
        tokens.invalidateUnused(userId, type, now);
        String raw = OpaqueToken.generate();
        tokens.save(new UserToken(userId, type, OpaqueToken.hash(raw), now.plus(validity(type)), now));
        return raw;
    }

    /**
     * Consumes a token. Locks the owner's user row, then the token row, so two concurrent uses of one link cannot both
     * succeed, and a consumer that goes on to revoke sessions keeps the lock order of AuthService.
     *
     * @return the owner, or empty if the token is malformed, unknown, of another type, used or expired (one answer for
     *     all, spec §6.1)
     */
    Optional<UUID> consume(String rawToken, UserTokenType type) {
        if (!OpaqueToken.isWellFormed(rawToken)) {
            return Optional.empty();
        }
        String hash = OpaqueToken.hash(rawToken);
        Optional<UUID> owner = tokens.findUserIdByTokenHashAndType(hash, type);
        if (owner.isEmpty() || users.lockById(owner.get()).isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<UserToken> token =
                tokens.findByTokenHashAndTypeForUpdate(hash, type).filter(t -> t.isUsable(now));
        token.ifPresent(t -> t.markUsed(now));
        return token.map(UserToken::getUserId);
    }

    Duration validity(UserTokenType type) {
        return switch (type) {
            case EMAIL_VERIFY -> properties.emailVerificationTtl();
            case PASSWORD_RESET -> properties.passwordResetTtl();
        };
    }
}
