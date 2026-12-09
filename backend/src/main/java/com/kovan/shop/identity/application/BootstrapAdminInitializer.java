package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.EmailMask;
import com.kovan.shop.identity.domain.EmailAddress;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the first admin at startup from BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD (spec §6.1 "İlk admin",
 * acceptance criterion 30). Runs in one transaction; any failure stops the application.
 *
 * <ul>
 *   <li>Neither value set: nothing happens. Only one set: startup fails.
 *   <li>The e-mail must be a valid address, the password must meet the password policy. Failures name the broken rule,
 *       never the password.
 *   <li>The ADMIN role row is locked, so instances starting at once create one admin.
 *   <li>An admin that is not deleted (banned ones included) exists already: nothing happens, with a warning to unset
 *       the values.
 *   <li>The e-mail belongs to another account: startup fails. Making that account admin would be dangerous, since
 *       whoever registered it chose its password (pre-account hijack).
 *   <li>Otherwise an ACTIVE, verified account with only the ADMIN role and no names is created.
 * </ul>
 */
@Component
class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    private final IdentityProperties.BootstrapAdmin settings;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    BootstrapAdminInitializer(
            IdentityProperties properties,
            UserRepository users,
            RoleRepository roles,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            Validator validator,
            TransactionTemplate transaction,
            Clock clock) {
        this(properties.bootstrapAdmin(), users, roles, passwordPolicy, passwordEncoder, validator, transaction, clock);
    }

    /** With explicit settings, for tests. */
    BootstrapAdminInitializer(
            IdentityProperties.BootstrapAdmin settings,
            UserRepository users,
            RoleRepository roles,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            Validator validator,
            TransactionTemplate transaction,
            Clock clock) {
        this.settings = settings;
        this.users = users;
        this.roles = roles;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!settings.isConfigured()) {
            return;
        }
        if (!IdentityProperties.BootstrapAdmin.isSet(settings.email())
                || !IdentityProperties.BootstrapAdmin.isSet(settings.password())) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD must be set together, or neither");
        }
        String email = EmailAddress.normalize(settings.email());
        if (!validator.validate(new EmailCandidate(email)).isEmpty()) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_EMAIL is not a valid e-mail address");
        }
        String password = settings.password();
        passwordPolicy.check(password, email).ifPresent(code -> {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD breaks the password policy: " + code);
        });
        transaction.executeWithoutResult(status -> createIfNoAdmin(email, password));
    }

    private void createIfNoAdmin(String email, String password) {
        if (roles.lockByCode(Role.ADMIN).isEmpty()) {
            throw new IllegalStateException("Role ADMIN is not seeded");
        }
        if (users.existsAdmin()) {
            log.warn("Bootstrap admin: an admin exists already, nothing to do. Unset BOOTSTRAP_ADMIN_EMAIL and"
                    + " BOOTSTRAP_ADMIN_PASSWORD; the password should not stay in the environment");
            return;
        }
        if (users.findByEmail(email).isPresent()) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_EMAIL belongs to an existing account; choose another address");
        }
        Role admin = roles.findByCode(Role.ADMIN).orElseThrow();
        Instant now = clock.instant();
        User user =
                new User(email, passwordEncoder.encode(password), null, null, UserStatus.ACTIVE, Set.of(admin), now);
        user.verifyEmail(now);
        users.saveAndFlush(user);
        log.info("Bootstrap admin created: user {} ({})", user.getId(), EmailMask.mask(email));
    }

    /** The e-mail rules of registration (spec §6.2). */
    private record EmailCandidate(
            @NotBlank @Email @Size(max = 254) String email) {}
}
