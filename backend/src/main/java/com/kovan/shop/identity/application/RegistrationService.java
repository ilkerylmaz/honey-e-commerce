package com.kovan.shop.identity.application;

import com.kovan.shop.identity.UserRegistered;
import com.kovan.shop.identity.domain.ConsentType;
import com.kovan.shop.identity.domain.EmailAddress;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserConsent;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.domain.UserTokenType;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserConsentRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Registration (spec §6.1). The caller cannot tell whether the e-mail was new: both outcomes return normally and take
 * about as long, because both hash the password, and both mails (verification or "you already have an account") are
 * dispatched the same way, after commit and asynchronously (IdentityMails), so neither response waits for SMTP.
 */
@Service
public class RegistrationService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "users_email_uk";

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    private final UserRepository users;
    private final RoleRepository roles;
    private final UserConsentRepository consents;
    private final PasswordEncoder passwordEncoder;
    private final EmailTokens emailTokens;
    private final IdentityMails mails;
    private final ApplicationEventPublisher events;
    private final IdentityProperties properties;
    private final TransactionTemplate transaction;
    private final Clock clock;

    RegistrationService(
            UserRepository users,
            RoleRepository roles,
            UserConsentRepository consents,
            PasswordEncoder passwordEncoder,
            EmailTokens emailTokens,
            IdentityMails mails,
            ApplicationEventPublisher events,
            IdentityProperties properties,
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.roles = roles;
        this.consents = consents;
        this.passwordEncoder = passwordEncoder;
        this.emailTokens = emailTokens;
        this.mails = mails;
        this.events = events;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
    }

    public void register(RegisterCommand command, ClientInfo client) {
        String email = EmailAddress.normalize(command.email());
        // Hashed before the lookup so that both branches pay for it.
        String passwordHash = passwordEncoder.encode(command.password());
        try {
            transaction.executeWithoutResult(status -> register(command, email, passwordHash, client));
        } catch (DataIntegrityViolationException ex) {
            if (!violates(ex, EMAIL_UNIQUE_CONSTRAINT)) {
                throw ex;
            }
            // A concurrent registration with the same e-mail won the unique constraint: answer as for an existing
            // account, including the notification to its owner.
            log.info("Registration lost a race on the unique e-mail; treated as an existing account");
            transaction.executeWithoutResult(status -> users.findByEmail(email).ifPresent(this::existingAccount));
        }
    }

    /** Hibernate reports the constraint name without the schema; strip one if a driver adds it. */
    static boolean violates(Throwable ex, String constraint) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                String name = violation.getConstraintName();
                return name.substring(name.lastIndexOf('.') + 1).equalsIgnoreCase(constraint);
            }
        }
        return false;
    }

    private void existingAccount(User existing) {
        // Deleted accounts carry an anonymised address and cannot match; this is a second line of defence.
        if (existing.getStatus() != UserStatus.DELETED) {
            mails.existingAccount(existing);
        }
        log.info("Registration attempted for existing user {}", existing.getId());
    }

    private void register(RegisterCommand command, String email, String passwordHash, ClientInfo client) {
        Optional<User> existing = users.findByEmail(email);
        if (existing.isPresent()) {
            existingAccount(existing.get());
            return;
        }
        Instant now = clock.instant();
        Role customer = roles.findByCode(Role.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("Role CUSTOMER is not seeded"));
        User user = users.saveAndFlush(new User(
                email,
                passwordHash,
                command.firstName(),
                command.lastName(),
                UserStatus.PENDING_VERIFICATION,
                Set.of(customer),
                now));
        IdentityProperties.Legal legal = properties.legal();
        consents.save(new UserConsent(
                user.getId(), ConsentType.MEMBERSHIP_AGREEMENT, legal.membershipAgreementVersion(), client.ip(), now));
        consents.save(new UserConsent(
                user.getId(), ConsentType.PRIVACY_NOTICE, legal.privacyNoticeVersion(), client.ip(), now));
        if (command.commercialMessageConsent()) {
            consents.save(new UserConsent(
                    user.getId(), ConsentType.COMMERCIAL_MESSAGE, legal.commercialMessageVersion(), client.ip(), now));
        }
        mails.emailVerification(user, emailTokens.issue(user.getId(), UserTokenType.EMAIL_VERIFY));
        events.publishEvent(new UserRegistered(user.getId()));
        log.info("Registered user {}", user.getId());
    }
}
