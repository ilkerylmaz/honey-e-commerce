package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.EmailAddress;
import com.kovan.shop.identity.domain.OpaqueToken;
import com.kovan.shop.identity.domain.RefreshToken;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.RefreshTokenRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login, refresh token rotation and logout (ADR-0003, spec §5 and §6.1). */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** bcrypt ignores everything after 72 bytes, and Spring Security's encoder rejects longer input. */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final SessionTokens sessionTokens;
    private final SessionRevocation sessionRevocation;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    /** Compared against when the e-mail is unknown, so that both cases take as long as a real check. */
    private final String dummyPasswordHash;

    AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            SessionTokens sessionTokens,
            SessionRevocation sessionRevocation,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.sessionTokens = sessionTokens;
        this.sessionRevocation = sessionRevocation;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(OpaqueToken.generate());
    }

    /**
     * Starts a new session (a new refresh token family). Unknown e-mail and wrong password fail identically with 401
     * AUTH_INVALID_CREDENTIALS; a banned account fails with 403 AUTH_ACCOUNT_DISABLED only after the right password.
     * Unverified accounts may log in.
     */
    @Transactional
    public IssuedTokens login(String email, String password, ClientInfo client) {
        Optional<User> account = users.findWithRolesByEmail(EmailAddress.normalize(email))
                // Deleted accounts have an anonymised e-mail and cannot match; this is a second line of defence.
                .filter(user -> user.getStatus() != UserStatus.DELETED);

        // Work package 1.4 adds the lockout check here: before the password check, for known and unknown e-mails alike.

        if (account.isEmpty()) {
            passwordMatches(password, dummyPasswordHash);
            log.info("Login failed: unknown account");
            throw invalidCredentials();
        }
        User user = account.get();
        if (!passwordMatches(password, user.getPasswordHash())) {
            log.info("Login failed: wrong password for user {}", user.getId());
            throw invalidCredentials();
        }
        if (user.getStatus() == UserStatus.BANNED) {
            log.info("Login refused: user {} is banned", user.getId());
            throw new DomainException(ErrorCodes.AUTH_ACCOUNT_DISABLED, HttpStatus.FORBIDDEN);
        }
        // Serialises with logout everywhere and password reset, so a revocation cannot miss this session.
        users.lockById(user.getId());
        // The checks above used the row as it was before the lock. A password reset or ban may have committed while
        // this
        // request waited; with the lock held, look again at the committed row.
        UserRepository.Credentials current =
                users.findCredentialsById(user.getId()).orElseThrow(AuthService::invalidCredentials);
        if (!current.getPasswordHash().equals(user.getPasswordHash())
                || UserStatus.DELETED.name().equals(current.getStatus())) {
            log.info("Login refused: credentials of user {} changed during the login", user.getId());
            throw invalidCredentials();
        }
        if (UserStatus.BANNED.name().equals(current.getStatus())) {
            log.info("Login refused: user {} was banned during the login", user.getId());
            throw new DomainException(ErrorCodes.AUTH_ACCOUNT_DISABLED, HttpStatus.FORBIDDEN);
        }
        SessionTokens.Issued issued = sessionTokens.startSession(user, client);
        log.info(
                "Login succeeded: user {}, session {}",
                user.getId(),
                issued.refreshToken().getFamilyId());
        return issued.tokens();
    }

    /**
     * Rotates a refresh token. Empty means 401 AUTH_REFRESH_INVALID. Revocations made on the way (reuse of a revoked
     * token, an ended session, an account that may no longer hold sessions) are committed even then, which is why this
     * returns rather than throws.
     *
     * <p>Locking: the owner's user row first (see {@link UserRepository#lockById}), then the token row. Every session
     * mutation takes the user lock, so concurrent rotations, logouts and revocations of one user run one after the
     * other and each sees the tokens the previous one committed.
     */
    @Transactional
    public Optional<IssuedTokens> refresh(String rawToken, ClientInfo client) {
        if (!OpaqueToken.isWellFormed(rawToken)) {
            return Optional.empty();
        }
        String hash = OpaqueToken.hash(rawToken);
        Optional<UUID> owner = refreshTokens.findUserIdByTokenHash(hash);
        if (owner.isEmpty() || users.lockById(owner.get()).isEmpty()) {
            return Optional.empty();
        }
        Optional<RefreshToken> found = refreshTokens.findByTokenHashForUpdate(hash);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        RefreshToken token = found.get();
        Instant now = clock.instant();
        if (token.isRevoked()) {
            // A token is presented again after rotation or logout: treat the session as stolen (ADR-0003).
            int revoked = refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.warn(
                    "Revoked refresh token reused: user {}, session {} closed ({} active tokens revoked)",
                    token.getUserId(),
                    token.getFamilyId(),
                    revoked);
            return Optional.empty();
        }
        if (!now.isBefore(sessionTokens.sessionEnd(token))) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.info(
                    "Refresh refused: session {} of user {} reached its maximum age",
                    token.getFamilyId(),
                    token.getUserId());
            return Optional.empty();
        }
        if (token.isExpired(now)) {
            return Optional.empty();
        }
        Optional<User> user = users.findWithRolesById(token.getUserId()).filter(AuthService::mayHoldSession);
        if (user.isEmpty()) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.info("Refresh refused: user {} may not hold sessions", token.getUserId());
            return Optional.empty();
        }
        SessionTokens.Issued issued = sessionTokens.continueSession(user.get(), token, client);
        token.rotate(issued.refreshToken(), now);
        return Optional.of(issued.tokens());
    }

    /** Ends the session of the given refresh token, if it is one. Unknown tokens are ignored. */
    @Transactional
    public void logout(String rawToken) {
        if (!OpaqueToken.isWellFormed(rawToken)) {
            return;
        }
        String hash = OpaqueToken.hash(rawToken);
        refreshTokens
                .findUserIdByTokenHash(hash)
                .flatMap(users::lockById)
                .ifPresent(userId -> refreshTokens
                        .findByTokenHash(hash)
                        .ifPresent(token -> refreshTokens.revokeFamily(token.getFamilyId(), clock.instant())));
    }

    /** Ends every session of the user. Access tokens stay valid until they expire (at most 15 minutes). */
    @Transactional
    public void logoutEverywhere(UUID userId) {
        int revoked = sessionRevocation.revokeAll(userId);
        log.info("Logout everywhere: user {} ({} active tokens revoked)", userId, revoked);
    }

    private static boolean mayHoldSession(User user) {
        return user.getStatus() == UserStatus.ACTIVE || user.getStatus() == UserStatus.PENDING_VERIFICATION;
    }

    private boolean passwordMatches(String password, String hash) {
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            // Cannot be a valid password (registration rejects it); still spend the time of a check.
            passwordEncoder.matches("x", dummyPasswordHash);
            return false;
        }
        return passwordEncoder.matches(password, hash);
    }

    private static DomainException invalidCredentials() {
        return new DomainException(ErrorCodes.AUTH_INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED);
    }
}
