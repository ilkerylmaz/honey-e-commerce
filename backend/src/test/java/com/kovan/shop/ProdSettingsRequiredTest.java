package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * prod refuses to start without the settings e-mail needs: the frontend URL (https), the SMTP host and the sender.
 * Each test starts the whole application in prod with one setting missing or spoiled.
 */
class ProdSettingsRequiredTest {

    /** Proves that the other tests fail for their own reason, not because the base settings are incomplete. */
    @Test
    void prodStartsWithAllSettings() {
        ProdStartup.run(ProdStartup.validSettings());
    }

    @Test
    void frontendUrlIsRequired() {
        assertFailsWith("app.frontend.url", "", "app.frontend");
    }

    @Test
    void frontendUrlMustUseHttps() {
        assertFailsWith("app.frontend.url", "http://shop.example", "must use https");
    }

    @Test
    void frontendUrlMustNotCarryUserInfo() {
        assertFailsWith("app.frontend.url", "https://shop.example@evil.example", "app.frontend");
    }

    @Test
    void mailHostIsRequired() {
        assertFailsWith("spring.mail.host", "", "MAIL_HOST (spring.mail.host) must be set");
    }

    @Test
    void mailFromIsRequired() {
        assertFailsWith("app.mail.from", "", "app.mail");
    }

    /** STARTTLS is mandatory in prod; credentials are optional (empty means no SMTP AUTH). */
    @Test
    void prodMailUsesStarttls() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application-prod.yml", new ClassPathResource("application-prod.yml"));

        assertThat(sources).anySatisfy(source -> {
            assertThat(source.getProperty("spring.mail.properties[mail.smtp.starttls.enable]"))
                    .isEqualTo(true);
            assertThat(source.getProperty("spring.mail.properties[mail.smtp.starttls.required]"))
                    .isEqualTo(true);
            assertThat(source.getProperty("spring.mail.username")).isEqualTo("${MAIL_USERNAME:}");
            assertThat(source.getProperty("app.frontend.require-https")).isEqualTo(true);
        });
    }

    private static void assertFailsWith(String setting, String value, String message) {
        Map<String, String> settings = ProdStartup.validSettings();
        settings.put(setting, value);

        assertThatThrownBy(() -> ProdStartup.run(settings)).hasStackTraceContaining(message);
    }
}
