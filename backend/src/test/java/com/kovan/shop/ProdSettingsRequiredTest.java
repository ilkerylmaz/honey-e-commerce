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
 * prod refuses to start without the settings e-mail needs: the frontend URL (https), the SMTP host and the sender;
 * without its own URL (https), with simulated payments, without the iyzico keys or with another iyzico than the sandbox;
 * and without the Supabase Storage URL (https) and service key for product images. Each test starts the whole application in prod with one setting missing or spoiled.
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

    /** The bank sends customers back there (spec F4 §8.1). */
    @Test
    void backendUrlIsRequired() {
        assertFailsWith("app.backend.url", "", "app.backend");
    }

    @Test
    void backendUrlMustUseHttps() {
        assertFailsWith(
                "app.backend.url", "http://api.shop.example", "app.backend.url (APP_BACKEND_URL) must use https");
    }

    /** An APP_PAYMENT_PROVIDER=mock copied from .env.example must not give goods away. */
    @Test
    void prodRefusesSimulatedPayments() {
        assertFailsWith("APP_PAYMENT_PROVIDER", "mock", "app.payment.provider (APP_PAYMENT_PROVIDER) must be iyzico");
    }

    @Test
    void iyzicoKeysAreRequired() {
        assertFailsWith("app.payment.iyzico.api-key", "", "app.payment.iyzico");
        assertFailsWith("app.payment.iyzico.secret-key", "", "app.payment.iyzico");
    }

    /** Not even prod takes real money (ADR-0004). */
    @Test
    void prodRefusesIyzicosLiveAddress() {
        assertFailsWith(
                "IYZICO_BASE_URL",
                "https://api.iyzipay.com",
                "app.payment.iyzico.base-url (IYZICO_BASE_URL) must be https://sandbox-api.iyzipay.com");
    }

    @Test
    void mailHostIsRequired() {
        assertFailsWith("spring.mail.host", "", "MAIL_HOST (spring.mail.host) must be set");
    }

    @Test
    void mailFromIsRequired() {
        assertFailsWith("app.mail.from", "", "app.mail");
    }

    /** prod stores product images in Supabase Storage (spec F2 §6.1); its URL and service key have no default. */
    @Test
    void supabaseUrlIsRequired() {
        assertFailsWith("app.storage.supabase.url", "", "app.storage.supabase");
    }

    @Test
    void supabaseUrlMustUseHttps() {
        assertFailsWith("app.storage.supabase.url", "http://project.supabase.example", "app.storage.supabase");
    }

    @Test
    void supabaseServiceKeyIsRequired() {
        assertFailsWith("app.storage.supabase.service-key", "", "app.storage.supabase");
    }

    /** The service key must not end up in the startup failure report. */
    @Test
    void startupFailureDoesNotPrintTheServiceKey() {
        Map<String, String> settings = ProdStartup.validSettings();
        settings.put("app.storage.supabase.url", "");
        settings.put("app.storage.supabase.service-key", "very-secret-service-key");

        assertThatThrownBy(() -> ProdStartup.run(settings))
                .hasStackTraceContaining("app.storage.supabase")
                .satisfies(ex -> assertThat(stackTrace(ex)).doesNotContain("very-secret-service-key"));
    }

    @Test
    void prodUsesSupabaseStorage() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application-prod.yml", new ClassPathResource("application-prod.yml"));

        assertThat(sources).anySatisfy(source -> {
            assertThat(source.getProperty("app.storage.provider")).isEqualTo("${APP_STORAGE_PROVIDER:supabase}");
            assertThat(source.getProperty("app.storage.required-provider")).isEqualTo("supabase");
        });
    }

    /** An APP_STORAGE_PROVIDER=local copied from .env.example must not move prod images to the server's disk. */
    @Test
    void prodRefusesTheLocalProvider() {
        Map<String, String> settings = ProdStartup.validSettings();
        settings.put("APP_STORAGE_PROVIDER", "local");

        assertThatThrownBy(() -> ProdStartup.run(settings))
                .hasStackTraceContaining("app.storage.provider (APP_STORAGE_PROVIDER) must be supabase");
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

    private static String stackTrace(Throwable ex) {
        java.io.StringWriter out = new java.io.StringWriter();
        ex.printStackTrace(new java.io.PrintWriter(out));
        return out.toString();
    }
}
