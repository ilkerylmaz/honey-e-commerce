package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.identity.UserBanned;
import com.kovan.shop.identity.application.UserAdminAction.Action;
import com.kovan.shop.identity.domain.AdminUserFilter;
import com.kovan.shop.identity.domain.AdminUserSummary;
import com.kovan.shop.identity.domain.ConsentType;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.AdminUserQueries;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserConsentRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everybody's accounts, for admins (spec F5 §5.4).
 *
 * <p>Every change locks the ADMIN role row, then asks whether the admin may still make it, then locks the account: lock
 * order as in {@link AccountService#delete}. The role lock lets these changes run one after the other, so of two admins
 * who ban each other at once the second is refused, and the last active admin stays. All of them throw 404
 * RESOURCE_NOT_FOUND for an unknown or deleted account.
 */
@Service
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final IdentityApi identity;
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserConsentRepository consents;
    private final AdminUserQueries queries;
    private final SessionRevocation sessions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AdminUserService(
            IdentityApi identity,
            UserRepository users,
            RoleRepository roles,
            UserConsentRepository consents,
            AdminUserQueries queries,
            SessionRevocation sessions,
            ApplicationEventPublisher events,
            Clock clock) {
        this.identity = identity;
        this.users = users;
        this.roles = roles;
        this.consents = consents;
        this.queries = queries;
        this.sessions = sessions;
        this.events = events;
        this.clock = clock;
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public Page<AdminUserSummary> list(AdminUserFilter filter, int page, int size) {
        return queries.find(filter, PageRequest.of(page, size));
    }

    /** A deleted account too, with what is left of it. */
    @Transactional(readOnly = true)
    public AdminUserView get(UUID userId) {
        User user = users.findWithRolesById(userId).orElseThrow(AdminUserService::notFound);
        return new AdminUserView(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                emailOf(user),
                user.getPhone(),
                user.getStatus(),
                user.getRoles().stream().map(Role::getCode).sorted().toList(),
                user.getCreatedAt(),
                user.getEmailVerifiedAt(),
                user.isLocked(clock.instant()) ? user.getLockedUntil() : null,
                consents.findActive(userId, ConsentType.COMMERCIAL_MESSAGE).isPresent(),
                banOf(user));
    }

    /**
     * Ends every session and cancels the unpaid order ({@link UserBanned}). Access tokens stay valid until they expire,
     * at most 15 minutes (ADR-0003).
     *
     * @throws DomainException 409 USER_SELF_CHANGE, USER_STATUS_CONFLICT (banned already) or ACCOUNT_LAST_ADMIN
     */
    @Transactional
    public void ban(UUID admin, UUID userId, String reason) {
        requireMayChange(admin);
        requireOther(admin, userId);
        User user = lock(userId);
        if (user.getStatus() == UserStatus.BANNED) {
            throw conflict(ErrorCodes.USER_STATUS_CONFLICT);
        }
        requireNotLastAdmin(user);
        Map<String, Object> before = UserAdminAction.state(user);
        user.ban(reason, admin, clock.instant());
        announce(admin, Action.USER_BANNED, user, before);
        events.publishEvent(new UserBanned(userId, admin));
        // Last: flushes the changes above, then clears the persistence context (bulk update).
        sessions.revokeAll(userId);
    }

    /**
     * The account goes back to what its e-mail allows, with the roles it had.
     *
     * @throws DomainException 409 USER_STATUS_CONFLICT if it is not banned
     */
    @Transactional
    public void unban(UUID admin, UUID userId) {
        requireMayChange(admin);
        User user = lock(userId);
        if (user.getStatus() != UserStatus.BANNED) {
            throw conflict(ErrorCodes.USER_STATUS_CONFLICT);
        }
        Map<String, Object> before = UserAdminAction.state(user);
        user.unban(clock.instant());
        announce(admin, Action.USER_UNBANNED, user, before);
    }

    /**
     * The permissions come with the next access token. Does nothing if the account is an admin already.
     *
     * @throws DomainException 409 USER_STATUS_CONFLICT if the account is not ACTIVE
     */
    @Transactional
    public void grantAdmin(UUID admin, UUID userId) {
        requireMayChange(admin);
        User user = lock(userId);
        if (user.hasRole(Role.ADMIN)) {
            return;
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw conflict(ErrorCodes.USER_STATUS_CONFLICT);
        }
        Map<String, Object> before = UserAdminAction.state(user);
        user.grant(role(Role.ADMIN), clock.instant());
        announce(admin, Action.ADMIN_ROLE_GRANTED, user, before);
    }

    /**
     * Ends every session; the account goes on as a customer. Does nothing if it is no admin.
     *
     * @throws DomainException 409 USER_SELF_CHANGE or ACCOUNT_LAST_ADMIN
     */
    @Transactional
    public void revokeAdmin(UUID admin, UUID userId) {
        requireMayChange(admin);
        requireOther(admin, userId);
        User user = lock(userId);
        if (!user.hasRole(Role.ADMIN)) {
            return;
        }
        requireNotLastAdmin(user);
        Map<String, Object> before = UserAdminAction.state(user);
        Instant now = clock.instant();
        user.revoke(Role.ADMIN, now);
        if (user.getRoles().isEmpty()) {
            user.grant(role(Role.CUSTOMER), now);
        }
        announce(admin, Action.ADMIN_ROLE_REVOKED, user, before);
        // Last, as in ban().
        sessions.revokeAll(userId);
    }

    /** The permission after the lock: whoever held the lock before may have banned this admin. */
    private void requireMayChange(UUID admin) {
        if (roles.lockByCode(Role.ADMIN).isEmpty()) {
            throw new IllegalStateException("Role ADMIN is not seeded");
        }
        identity.requirePermission(admin, Permissions.USER_MANAGE);
    }

    private static void requireOther(UUID admin, UUID userId) {
        if (admin.equals(userId)) {
            throw conflict(ErrorCodes.USER_SELF_CHANGE);
        }
    }

    /** Locks the row before the account is read, so that it is read as committed. */
    private User lock(UUID userId) {
        return users.lockById(userId)
                .flatMap(users::findWithRolesById)
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .orElseThrow(AdminUserService::notFound);
    }

    private void requireNotLastAdmin(User user) {
        if (user.getStatus() == UserStatus.ACTIVE
                && user.hasRole(Role.ADMIN)
                && !users.existsOtherActiveAdmin(user.getId())) {
            throw conflict(ErrorCodes.ACCOUNT_LAST_ADMIN);
        }
    }

    private void announce(UUID admin, Action action, User user, Map<String, Object> before) {
        events.publishEvent(new UserAdminAction(admin, action, user.getId(), before, UserAdminAction.state(user)));
        log.info("{}: user {} by admin {}", action, user.getId(), admin);
    }

    private Role role(String code) {
        return roles.findByCode(code).orElseThrow(() -> new IllegalStateException("Role " + code + " is not seeded"));
    }

    private AdminUserView.Ban banOf(User user) {
        if (user.getBannedAt() == null) {
            return null;
        }
        String bannedBy = users.findById(user.getBannedBy())
                .map(AdminUserService::emailOf)
                .orElse(null);
        return new AdminUserView.Ban(user.getBannedAt(), user.getBanReason(), bannedBy);
    }

    /** The column of a deleted account holds no address ({@link User#anonymisedEmail}). */
    private static String emailOf(User user) {
        return user.getStatus() == UserStatus.DELETED ? null : user.getEmail();
    }

    private static DomainException conflict(String code) {
        return new DomainException(code, HttpStatus.CONFLICT);
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }
}
