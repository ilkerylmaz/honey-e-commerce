package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.AccessTokenClaims;
import com.kovan.shop.common.infrastructure.security.JwtProperties;
import com.kovan.shop.identity.domain.OpaqueToken;
import com.kovan.shop.identity.domain.Permission;
import com.kovan.shop.identity.domain.RefreshToken;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.infrastructure.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Issues the token pair of a session: an access token (JWT) and a refresh token in the session's family. */
@Component
class SessionTokens {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;
    private final IdentityProperties identityProperties;
    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    SessionTokens(
            JwtEncoder jwtEncoder,
            JwtProperties jwtProperties,
            IdentityProperties identityProperties,
            RefreshTokenRepository refreshTokens,
            Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
        this.identityProperties = identityProperties;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    /** Starts a new session (a new family). {@code user} must have its roles and permissions loaded. */
    Issued startSession(User user, ClientInfo client) {
        return issue(user, UUID.randomUUID(), clock.instant(), client);
    }

    /** Continues the session of {@code predecessor}. {@code user} must have its roles and permissions loaded. */
    Issued continueSession(User user, RefreshToken predecessor, ClientInfo client) {
        return issue(user, predecessor.getFamilyId(), predecessor.getSessionStartedAt(), client);
    }

    /** The instant after which the session may not be refreshed any more, whatever its tokens say. */
    Instant sessionEnd(RefreshToken token) {
        return token.getSessionStartedAt().plus(identityProperties.sessionMaxAge());
    }

    private Issued issue(User user, UUID familyId, Instant sessionStartedAt, ClientInfo client) {
        Instant now = clock.instant();
        // Sliding expiry, but never past the session cap; the cookie's Max-Age follows the token.
        Instant slidingExpiry = now.plus(identityProperties.refreshTokenTtl());
        Instant sessionEnd = sessionStartedAt.plus(identityProperties.sessionMaxAge());
        Instant expiresAt = slidingExpiry.isBefore(sessionEnd) ? slidingExpiry : sessionEnd;
        String raw = OpaqueToken.generate();
        RefreshToken refreshToken = refreshTokens.save(new RefreshToken(
                user.getId(),
                OpaqueToken.hash(raw),
                familyId,
                sessionStartedAt,
                expiresAt,
                client.ip(),
                client.userAgent(),
                now));
        String accessToken = accessToken(user, familyId, now);
        return new Issued(
                new IssuedTokens(accessToken, jwtProperties.accessTokenTtl(), raw, Duration.between(now, expiresAt)),
                refreshToken);
    }

    private String accessToken(User user, UUID familyId, Instant now) {
        List<String> roles =
                user.getRoles().stream().map(Role::getCode).sorted().toList();
        List<String> permissions = user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getCode)
                .distinct()
                .sorted()
                .toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(jwtProperties.accessTokenTtl()))
                .claim(AccessTokenClaims.SESSION, familyId.toString())
                .claim(AccessTokenClaims.ROLES, roles)
                .claim(AccessTokenClaims.PERMISSIONS, permissions)
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    record Issued(IssuedTokens tokens, RefreshToken refreshToken) {}
}
