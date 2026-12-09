package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import com.kovan.shop.identity.UserDeleted;
import com.kovan.shop.identity.domain.ConsentType;
import com.kovan.shop.identity.domain.OpaqueToken;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.infrastructure.AddressRepository;
import com.kovan.shop.identity.infrastructure.RefreshTokenRepository;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserConsentRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import com.kovan.shop.identity.infrastructure.UserTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Password change and account deletion (spec §6.1, acceptance criteria 21, 22, 27 and 28). Both ask for the current
 * password. A wrong one fails with 400 AUTH_CURRENT_PASSWORD_INCORRECT and is not counted towards the login lockout;
 * the per-user rate limits of the endpoints bound guessing (spec §6.3, user decision).
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountAccess accounts;
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final UserTokenRepository userTokens;
    private final AddressRepository addresses;
    private final UserConsentRepository consents;
    private final PasswordVerifier passwordVerifier;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final IdentityMails mails;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AccountService(
            AccountAccess accounts,
            UserRepository users,
            RoleRepository roles,
            RefreshTokenRepository refreshTokens,
            UserTokenRepository userTokens,
            AddressRepository addresses,
            UserConsentRepository consents,
            PasswordVerifier passwordVerifier,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            IdentityMails mails,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            Clock clock) {
        this.accounts = accounts;
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.userTokens = userTokens;
        this.addresses = addresses;
        this.consents = consents;
        this.passwordVerifier = passwordVerifier;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.mails = mails;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Sets a new password and ends every other session; the session {@code sessionId} (the access token's {@code sid})
     * stays. Access tokens of the other sessions stay valid until they expire, at most 15 minutes (ADR-0003). Mails
     * "your password was changed" after commit. Lock order: user row, then tokens.
     *
     * @param sessionId the refresh token family of the caller, or null to end every session
     */
    @Transactional
    public void changePassword(UUID userId, UUID sessionId, String currentPassword, String newPassword) {
        User user = accounts.lockLive(userId);
        checkPassword(user, currentPassword, "Password change");
        // The request has no e-mail, so the "not the e-mail itself" rule is checked here.
        passwordPolicy.check(newPassword, user.getEmail()).ifPresent(code -> {
            throw new FieldValidationException(PasswordResetService.NEW_PASSWORD_FIELD, code);
        });
        Instant now = clock.instant();
        user.changePassword(passwordEncoder.encode(newPassword), now);
        mails.passwordChanged(user);
        // Last: flushes the change above, then clears the persistence context (bulk update).
        int revoked = sessionId == null
                ? refreshTokens.revokeAllOfUser(userId, now)
                : refreshTokens.revokeAllOfUserExceptFamily(userId, sessionId, now);
        log.info("Password changed: user {} ({} active tokens of other sessions revoked)", userId, revoked);
    }

    /**
     * Deletes the account in one transaction (spec §6.1 "Hesap silme"): anonymises the user row, deletes addresses,
     * e-mail tokens and refresh tokens (soft delete, so no cascade does it), withdraws the commercial message consent
     * and keeps the consent rows, publishes {@link UserDeleted}.
     *
     * <p>The last ACTIVE admin cannot delete itself (409 ACCOUNT_LAST_ADMIN). Lock order role row, then user row, as in
     * the first-admin creation: an admin locks the ADMIN role first, so two admins deleting each other at once run one
     * after the other and the second sees that it is the last. Whether the user is an admin is read before any lock; if
     * it became one in between, the transaction is rolled back and run once more with the role locked first, so the
     * role lock is never taken after the user lock.
     *
     * <p>Not {@code @Transactional}: it runs its own transactions.
     */
    public void delete(UUID userId, String password) {
        boolean admin = Boolean.TRUE.equals(transaction.execute(status -> users.hasRole(userId, Role.ADMIN)));
        try {
            transaction.executeWithoutResult(status -> delete(userId, password, admin));
        } catch (AdminRoleNotLocked ex) {
            log.info("Account deletion of user {} restarted: the account became an admin", userId);
            transaction.executeWithoutResult(status -> delete(userId, password, true));
        }
    }

    private void delete(UUID userId, String password, boolean lockAdminRole) {
        if (lockAdminRole && roles.lockByCode(Role.ADMIN).isEmpty()) {
            throw new IllegalStateException("Role ADMIN is not seeded");
        }
        User user = accounts.lockLive(userId);
        if (user.hasRole(Role.ADMIN) && !lockAdminRole) {
            throw new AdminRoleNotLocked();
        }
        checkPassword(user, password, "Account deletion");
        if (user.hasRole(Role.ADMIN) && !users.existsOtherActiveAdmin(userId)) {
            log.info("Account deletion refused: user {} is the last active admin", userId);
            throw new DomainException(ErrorCodes.ACCOUNT_LAST_ADMIN, HttpStatus.CONFLICT);
        }
        Instant now = clock.instant();
        user.markDeleted(passwordEncoder.encode(OpaqueToken.generate()), now);
        // The row stays as evidence; the consent itself ends with the account.
        consents.findActive(userId, ConsentType.COMMERCIAL_MESSAGE).ifPresent(consent -> consent.revoke(now));
        events.publishEvent(new UserDeleted(userId));
        // Last: the first bulk delete flushes the changes above, then the persistence context is cleared.
        int deletedAddresses = addresses.deleteAllOfUser(userId);
        userTokens.deleteAllOfUser(userId);
        int deletedSessions = refreshTokens.deleteAllOfUser(userId);
        log.info(
                "Account deleted: user {} ({} addresses and {} refresh tokens deleted)",
                userId,
                deletedAddresses,
                deletedSessions);
    }

    /** The user became an admin after the role check: roll back and start again with the role locked first. */
    private static final class AdminRoleNotLocked extends RuntimeException {
        AdminRoleNotLocked() {
            super(null, null, false, false);
        }
    }

    private void checkPassword(User user, String password, String action) {
        if (!passwordVerifier.matches(password, user.getPasswordHash())) {
            log.info("{} refused: wrong current password for user {}", action, user.getId());
            throw new DomainException(ErrorCodes.AUTH_CURRENT_PASSWORD_INCORRECT, HttpStatus.BAD_REQUEST);
        }
    }
}
