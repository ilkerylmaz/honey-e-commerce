package com.kovan.shop.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.identity.infrastructure.RoleRepository;
import com.kovan.shop.identity.infrastructure.UserRepository;
import jakarta.validation.Validator;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The first admin (spec §6.1 "İlk admin", acceptance criterion 30). The test database is shared and other tests create
 * admins, so each case runs in a transaction that is rolled back, after retiring the existing admins inside it. The
 * initializer joins that transaction. BootstrapAdminStartupTest shows that a failure stops the application.
 */
@ExtendWith(OutputCaptureExtension.class)
class BootstrapAdminTest extends IntegrationTest {

    private static final String PASSWORD = "Kovan-Yönetici-2026!";

    @Autowired
    private UserRepository users;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private PasswordPolicy passwordPolicy;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Validator validator;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private Clock clock;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void createsAnActiveVerifiedAdminOnceOnly() {
        String email = uniqueEmail();
        withoutAdmins(() -> {
            run(" " + email.toUpperCase() + " ", PASSWORD);

            Map<String, Object> admin =
                    jdbc.sql("""
                            SELECT u.id, u.status, u.email_verified_at IS NOT NULL AS verified, u.password_hash,
                                   array_to_string(array_agg(r.code), ',') AS roles
                            FROM shop.users u
                            JOIN shop.user_roles ur ON ur.user_id = u.id
                            JOIN shop.roles r ON r.id = ur.role_id
                            WHERE u.email = :email
                            GROUP BY u.id
                            """).param("email", email).query().singleRow();
            assertThat(admin)
                    .containsEntry("status", "ACTIVE")
                    .containsEntry("verified", true)
                    .containsEntry("roles", "ADMIN");
            assertThat(passwordEncoder.matches(PASSWORD, (String) admin.get("password_hash")))
                    .isTrue();

            // Second start, same or other values: an admin exists, nothing is created.
            run(email, PASSWORD);
            run(uniqueEmail(), PASSWORD);
            assertThat(adminCount()).isEqualTo(1);
        });
    }

    @Test
    void doesNothingWithoutSettings() {
        withoutAdmins(() -> {
            run(null, null);
            run("", "  ");
            assertThat(adminCount()).isZero();
        });
    }

    /** An admin that exists already (here: the ones other tests created) is enough; the values may stay set. */
    @Test
    void doesNothingWhenAnAdminExists() {
        String email = uniqueEmail();
        inRolledBackTransaction(() -> {
            jdbc.sql("""
                            INSERT INTO shop.user_roles (user_id, role_id)
                            SELECT :id, r.id FROM shop.roles r WHERE r.code = 'ADMIN'
                            """).param("id", insertUser(uniqueEmail(), "BANNED")).update();
            run(email, PASSWORD);
            assertThat(users.findByEmail(email)).isEmpty();
        });
    }

    @Test
    void oneValueWithoutTheOtherStopsStartup() {
        withoutAdmins(() -> {
            assertFails(uniqueEmail(), null, "must be set together");
            assertFails(null, PASSWORD, "must be set together");
            assertFails("  ", PASSWORD, "must be set together");
            assertThat(adminCount()).isZero();
        });
    }

    @Test
    void invalidEmailStopsStartup() {
        withoutAdmins(() -> {
            assertFails("not-an-email", PASSWORD, "BOOTSTRAP_ADMIN_EMAIL is not a valid e-mail address");
            assertFails("a@b@example.com", PASSWORD, "BOOTSTRAP_ADMIN_EMAIL is not a valid e-mail address");
        });
    }

    /** The message names the broken rule, never the password. */
    @Test
    void passwordAgainstThePolicyStopsStartup() {
        String email = uniqueEmail();
        withoutAdmins(() -> {
            assertFails(email, "Kısa-1", "PASSWORD_TOO_SHORT");
            assertFails(email, "password123", "PASSWORD_TOO_COMMON");
            assertFails(email, email, "PASSWORD_TOO_COMMON");
            assertFails(email, "Çok-Uzun-Şifre-".repeat(6), "PASSWORD_TOO_LONG");
            assertThat(adminCount()).isZero();
        });
    }

    /** Making an existing account admin would hand admin rights to whoever chose its password. */
    @Test
    void emailOfAnExistingAccountStopsStartup() {
        String email = uniqueEmail();
        withoutAdmins(() -> {
            UUID existing = insertUser(email, "PENDING_VERIFICATION");
            assertFails(email.toUpperCase(), PASSWORD, "belongs to an existing account");
            assertThat(adminCount()).isZero();
            assertThat(jdbc.sql("SELECT count(*) FROM shop.user_roles WHERE user_id = :id")
                            .param("id", existing)
                            .query(Integer.class)
                            .single())
                    .isZero();
        });
    }

    /** Acceptance criterion 32 for the bootstrap: neither the password nor the full address reaches the logs. */
    @Test
    void secretsDoNotReachTheLogs(CapturedOutput output) {
        LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
        List<String> loggers = List.of("com.kovan.shop", "org.hibernate.SQL", "org.springframework.jdbc");
        Map<String, LogLevel> original = new LinkedHashMap<>();
        for (String logger : loggers) {
            LoggerConfiguration configuration = logging.getLoggerConfiguration(logger);
            original.put(logger, configuration == null ? null : configuration.getConfiguredLevel());
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
        String email = uniqueEmail();
        String weak = "password123";
        try {
            withoutAdmins(() -> {
                assertFails(email, weak, "PASSWORD_TOO_COMMON");
                run(email, PASSWORD);
            });
        } finally {
            original.forEach(logging::setLogLevel);
        }

        assertThat(output.getAll()).contains("Bootstrap admin created").contains("u***@example.com");
        assertThat(output.getAll()).doesNotContain(PASSWORD, weak, email);
    }

    private void run(String email, String password) {
        new BootstrapAdminInitializer(
                        new IdentityProperties.BootstrapAdmin(email, password),
                        users,
                        roles,
                        passwordPolicy,
                        passwordEncoder,
                        validator,
                        transaction,
                        clock)
                .run(new DefaultApplicationArguments());
    }

    private void assertFails(String email, String password, String message) {
        assertThatThrownBy(() -> run(email, password))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(message)
                .satisfies(ex -> {
                    if (password != null) {
                        assertThat(ex.getMessage()).doesNotContain(password);
                    }
                });
    }

    /** Runs {@code body} in a rolled-back transaction in which no admin exists. */
    private void withoutAdmins(Runnable body) {
        inRolledBackTransaction(() -> {
            jdbc.sql("""
                            UPDATE shop.users SET status = 'DELETED', deleted_at = now(),
                                banned_at = NULL, ban_reason = NULL, banned_by = NULL
                            WHERE status <> 'DELETED' AND id IN (
                                SELECT ur.user_id FROM shop.user_roles ur
                                JOIN shop.roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN')
                            """).update();
            assertThat(adminCount()).isZero();
            body.run();
        });
    }

    private void inRolledBackTransaction(Runnable body) {
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            body.run();
        });
    }

    private int adminCount() {
        return jdbc.sql("""
                        SELECT count(*) FROM shop.users u
                        JOIN shop.user_roles ur ON ur.user_id = u.id
                        JOIN shop.roles r ON r.id = ur.role_id
                        WHERE r.code = 'ADMIN' AND u.status <> 'DELETED'
                        """).query(Integer.class).single();
    }

    private UUID insertUser(String email, String status) {
        return jdbc.sql("""
                        INSERT INTO shop.users (email, password_hash, status, created_at, updated_at)
                        VALUES (:email, '{noop}x', :status, now(), now()) RETURNING id
                        """)
                .param("email", email)
                .param("status", status)
                .query(UUID.class)
                .single();
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}
