package com.kovan.shop.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.kovan.shop.identity.UserRegistered;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.domain.UserStatus;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserConsentRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** The race between two registrations of one e-mail; integration tests cover the ordinary paths. */
class RegistrationServiceTest {

    private static final String EMAIL = "race@example.com";

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final EmailTokens emailTokens = mock(EmailTokens.class);
    private final IdentityMails mails = mock(IdentityMails.class);
    private RegistrationService service;

    @BeforeEach
    void setUp() {
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenReturn("{bcrypt}hash");
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(roles.findByCode(Role.CUSTOMER)).thenReturn(Optional.of(mock(Role.class)));
        service = new RegistrationService(
                users,
                roles,
                mock(UserConsentRepository.class),
                encoder,
                emailTokens,
                mails,
                events,
                new IdentityProperties(
                        Duration.ofDays(30),
                        Duration.ofDays(90),
                        Duration.ofHours(24),
                        Duration.ofHours(1),
                        new IdentityProperties.Legal("1.0", "1.0", "1.0"),
                        new IdentityProperties.Lockout(5, Duration.ofMinutes(15), Duration.ofHours(24)),
                        null,
                        null),
                new TransactionTemplate(transactions),
                Clock.systemUTC());
    }

    @Test
    void losingTheUniqueEmailRaceIsAnsweredAsAnExistingAccount() {
        User winner = mock(User.class);
        UUID winnerId = UUID.randomUUID();
        when(winner.getId()).thenReturn(winnerId);
        when(winner.getStatus()).thenReturn(UserStatus.PENDING_VERIFICATION);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty(), Optional.of(winner));
        when(users.saveAndFlush(any())).thenThrow(violation("users_email_uk"));

        service.register(command(), new ClientInfo("127.0.0.1", null));

        verify(mails).existingAccount(winner);
        verify(mails, never()).emailVerification(any(), any());
        verify(events, never()).publishEvent(any(UserRegistered.class));
    }

    @Test
    void schemaQualifiedConstraintNameIsRecognised() {
        assertThat(RegistrationService.violates(violation("shop.users_email_uk"), "users_email_uk"))
                .isTrue();
    }

    @Test
    void otherIntegrityViolationsAreNotSwallowed() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());
        DataIntegrityViolationException other = violation("users_email_length_ck");
        when(users.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.register(command(), new ClientInfo("127.0.0.1", null)))
                .isSameAs(other);
        verify(events, never()).publishEvent(any(Object.class));
        verifyNoInteractions(mails);
    }

    private static RegisterCommand command() {
        return new RegisterCommand(EMAIL, "Bal-Kovanı-2026!", "Ayşe", "Yılmaz", false);
    }

    private static DataIntegrityViolationException violation(String constraint) {
        return new DataIntegrityViolationException(
                "could not execute statement",
                new ConstraintViolationException("duplicate", new SQLException("duplicate"), constraint));
    }
}
