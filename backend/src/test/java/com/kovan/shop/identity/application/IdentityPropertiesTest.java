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
                    "app.identity.legal.commercial-message-version=1.0");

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
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"email-verification-ttl", "password-reset-ttl"})
    void linkValiditiesAreRequired(String property) {
        runner.withPropertyValues("app.identity." + property + "=")
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties(IdentityProperties.class)
    static class Properties {}
}
