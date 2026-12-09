package com.kovan.shop.identity.application;

import com.kovan.shop.identity.domain.ConsentType;
import com.kovan.shop.identity.domain.Permission;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserConsent;
import com.kovan.shop.identity.infrastructure.UserConsentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** GET and PATCH /me (spec §6, acceptance criterion 23). */
@Service
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    private final AccountAccess accounts;
    private final UserConsentRepository consents;
    private final IdentityProperties properties;
    private final Clock clock;

    ProfileService(AccountAccess accounts, UserConsentRepository consents, IdentityProperties properties, Clock clock) {
        this.accounts = accounts;
        this.consents = consents;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ProfileView get(UUID userId) {
        return view(accounts.live(userId));
    }

    /**
     * Applies the non-null fields under the user row lock. The commercial message consent is a separate record: giving
     * it writes a new consent (document version, IP, time), withdrawing it revokes the active one, and the same value as
     * now writes nothing, unless the active consent is for an older document version: then it is revoked and a new one
     * for the current version is written.
     */
    @Transactional
    public ProfileView update(UUID userId, ProfileUpdate update, ClientInfo client) {
        User user = accounts.lockLive(userId);
        Instant now = clock.instant();
        String phone = update.phone() == null ? user.getPhone() : emptyToNull(update.phone());
        user.updateProfile(
                update.firstName() == null ? user.getFirstName() : update.firstName(),
                update.lastName() == null ? user.getLastName() : update.lastName(),
                phone,
                now);
        if (update.commercialMessageConsent() != null) {
            changeCommercialMessageConsent(userId, update.commercialMessageConsent(), client, now);
        }
        log.info("Profile updated: user {}", userId);
        return view(user);
    }

    private void changeCommercialMessageConsent(UUID userId, boolean wanted, ClientInfo client, Instant now) {
        Optional<UserConsent> active = consents.findActive(userId, ConsentType.COMMERCIAL_MESSAGE);
        String currentVersion = properties.legal().commercialMessageVersion();
        if (wanted && active.isPresent() && !active.get().getDocumentVersion().equals(currentVersion)) {
            // Given for an older text: the new one is accepted now. Revoked and flushed first, because Hibernate runs
            // inserts before updates and user_consents_active_uk allows one active row.
            active.get().revoke(now);
            consents.flush();
            active = Optional.empty();
            log.info("Commercial message consent of user {} renewed for the current document version", userId);
        }
        if (wanted && active.isEmpty()) {
            consents.save(new UserConsent(userId, ConsentType.COMMERCIAL_MESSAGE, currentVersion, client.ip(), now));
            log.info("Commercial message consent given: user {}", userId);
        } else if (!wanted && active.isPresent()) {
            active.get().revoke(now);
            log.info("Commercial message consent withdrawn: user {}", userId);
        }
    }

    private ProfileView view(User user) {
        List<String> roles =
                user.getRoles().stream().map(Role::getCode).sorted().toList();
        List<String> permissions = user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getCode)
                .distinct()
                .sorted()
                .toList();
        // Flushed first by the query, so a consent saved in this transaction counts.
        boolean commercialMessages = consents.findActive(user.getId(), ConsentType.COMMERCIAL_MESSAGE)
                .isPresent();
        return new ProfileView(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.isEmailVerified(),
                commercialMessages,
                roles,
                permissions,
                user.getCreatedAt());
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }
}
