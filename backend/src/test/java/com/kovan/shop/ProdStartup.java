package com.kovan.shop;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Starts the whole application in the prod profile against the test database, with every required setting present
 * unless overridden. Startup-failure tests remove or spoil one setting at a time.
 */
final class ProdStartup {

    private ProdStartup() {}

    static Map<String, String> validSettings() {
        TestJwtKeys keys = TestJwtKeys.generate();
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put("spring.datasource.url", IntegrationTest.POSTGRES.getJdbcUrl());
        settings.put("spring.datasource.username", IntegrationTest.POSTGRES.getUsername());
        settings.put("spring.datasource.password", IntegrationTest.POSTGRES.getPassword());
        settings.put("server.port", "0");
        settings.put("app.jwt.private-key", keys.privatePem());
        settings.put("app.jwt.public-key", keys.publicPem());
        settings.put("app.frontend.url", "https://shop.example");
        settings.put("app.backend.url", "https://api.shop.example");
        settings.put("app.payment.iyzico.api-key", "test-api-key");
        settings.put("app.payment.iyzico.secret-key", "test-secret-key");
        settings.put("spring.mail.host", "smtp.example");
        settings.put("app.mail.from", "Kovan <no-reply@shop.example>");
        // Product images go to Supabase Storage in prod; nothing is uploaded at startup.
        settings.put("app.storage.supabase.url", "https://project.supabase.example");
        settings.put("app.storage.supabase.service-key", "test-service-key");
        return settings;
    }

    /** Each setting once: a repeated command line option would be joined with a comma. */
    static void run(Map<String, String> settings) {
        String[] args = settings.entrySet().stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
                .toArray(String[]::new);
        new SpringApplicationBuilder(ShopApplication.class)
                .profiles("prod")
                .run(args)
                .close();
    }
}
