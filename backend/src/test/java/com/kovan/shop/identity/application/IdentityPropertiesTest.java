package com.kovan.shop.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Invalid identity settings stop the application at startup instead of failing at the first registration. */
class IdentityPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Properties.class)
            .withPropertyValues(
                    "app.identity.refresh-token-ttl=30d",
                    "app.identity.session-max-age=90d",
                    "app.identity.email-verification-ttl=24h",
                    "app.identity.password-reset-ttl=1h",
                    "app.identity.legal.membership-agreement-version=1.0",
                    "app.identity.legal.privacy-notice-version=1.0",
                    "app.identity.legal.commercial-message-version=1.0")
            .withPropertyValues(LOCKOUT_AND_RATE_LIMITS);

    private static final String[] LOCKOUT_AND_RATE_LIMITS = {
        "app.identity.lockout.max-attempts=5",
        "app.identity.lockout.duration=15m",
        "app.identity.lockout.notify-interval=24h",
        "app.identity.rate-limits.login-per-ip.capacity=20",
        "app.identity.rate-limits.login-per-ip.period=1m",
        "app.identity.rate-limits.register-per-ip.capacity=5",
        "app.identity.rate-limits.register-per-ip.period=1h",
        "app.identity.rate-limits.forgot-password-per-ip.capacity=10",
        "app.identity.rate-limits.forgot-password-per-ip.period=1h",
        "app.identity.rate-limits.forgot-password-per-email.capacity=3",
        "app.identity.rate-limits.forgot-password-per-email.period=1h",
        "app.identity.rate-limits.resend-verification-per-user.capacity=3",
        "app.identity.rate-limits.resend-verification-per-user.period=1h",
        "app.identity.rate-limits.refresh-per-ip.capacity=60",
        "app.identity.rate-limits.refresh-per-ip.period=1m",
        "app.identity.rate-limits.verify-email-per-ip.capacity=20",
        "app.identity.rate-limits.verify-email-per-ip.period=1h",
        "app.identity.rate-limits.reset-password-per-ip.capacity=20",
        "app.identity.rate-limits.reset-password-per-ip.period=1h",
        "app.identity.rate-limits.change-password-per-user.capacity=5",
        "app.identity.rate-limits.change-password-per-user.period=15m",
        "app.identity.rate-limits.deletion-per-user.capacity=5",
        "app.identity.rate-limits.deletion-per-user.period=15m",
        "app.identity.rate-limits.profile-update-per-user.capacity=30",
        "app.identity.rate-limits.profile-update-per-user.period=15m",
        "app.identity.rate-limits.logout-per-ip.capacity=30",
        "app.identity.rate-limits.logout-per-ip.period=1m",
        "app.identity.rate-limits.logout-all-per-ip.capacity=30",
        "app.identity.rate-limits.logout-all-per-ip.period=1m"
    };

    @Test
    void validSettingsBind() {
        runner.run(
                context -> assertThat(context.getBean(IdentityProperties.class).sessionMaxAge())
                        .hasDays(90));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "123456789012345678901"})
    void legalVersionsMustFitTheConsentColumn(String version) {
        runner.withPropertyValues("app.identity.legal.privacy-notice-version=" + version)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void sessionMaxAgeIsRequired() {
        new ApplicationContextRunner()
                .withUserConfiguration(Properties.class)
                .withPropertyValues(
                        "app.identity.refresh-token-ttl=30d",
                        "app.identity.email-verification-ttl=24h",
                        "app.identity.password-reset-ttl=1h",
                        "app.identity.legal.membership-agreement-version=1.0",
                        "app.identity.legal.privacy-notice-version=1.0",
                        "app.identity.legal.commercial-message-version=1.0")
                .withPropertyValues(LOCKOUT_AND_RATE_LIMITS)
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"email-verification-ttl", "password-reset-ttl"})
    void linkValiditiesAreRequired(String property) {
        runner.withPropertyValues("app.identity." + property + "=")
                .run(context -> assertThat(context).hasFailed());
    }

    /** Without a bootstrap admin block the settings bind to "not configured". */
    @Test
    void bootstrapAdminIsOptional() {
        runner.run(context -> assertThat(context.getBean(IdentityProperties.class)
                        .bootstrapAdmin()
                        .isConfigured())
                .isFalse());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "lockout.max-attempts=0",
                "lockout.duration=",
                "lockout.notify-interval=",
                "rate-limits.login-per-ip.capacity=0"
            })
    void lockoutAndRateLimitsAreChecked(String setting) {
        runner.withPropertyValues("app.identity." + setting)
                .run(context -> assertThat(context).hasFailed());
    }

    /** The bootstrap password must not end up in a log line or an error message through toString. */
    @Test
    void bootstrapAdminToStringHidesTheValues() {
        assertThat(new IdentityProperties.BootstrapAdmin("admin@example.com", "Gizli-Şifre-123").toString())
                .doesNotContain("admin@example.com", "Gizli-Şifre-123");
    }

    @EnableConfigurationProperties(IdentityProperties.class)
    static class Properties {}
}
