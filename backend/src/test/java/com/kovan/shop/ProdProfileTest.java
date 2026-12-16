package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@ActiveProfiles(profiles = "prod", inheritProfiles = false)
class ProdProfileTest extends IntegrationTest {

    /** prod refuses to start without keys (see JwtKeysRequiredTest). */
    private static final TestJwtKeys KEYS = TestJwtKeys.generate();

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.private-key", KEYS::privatePem);
        registry.add("app.jwt.public-key", KEYS::publicPem);
        registry.add("app.scheduling.enabled", () -> "false");
        // prod has no defaults for these either (see ProdSettingsRequiredTest).
        registry.add("app.frontend.url", () -> "https://shop.example");
        registry.add("app.backend.url", () -> "https://api.shop.example");
        registry.add("app.payment.iyzico.api-key", () -> "test-api-key");
        registry.add("app.payment.iyzico.secret-key", () -> "test-secret-key");
        registry.add("spring.mail.host", () -> "smtp.example");
        registry.add("app.mail.from", () -> "Kovan <no-reply@shop.example>");
        registry.add("app.storage.supabase.url", () -> "https://project.supabase.example");
        registry.add("app.storage.supabase.service-key", () -> "test-service-key");
    }

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/swagger-ui/index.html"})
    void apiDocumentationIsDisabled(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(404);
    }

    /** The simulated bank (spec F4 §8.1). */
    @Test
    void paymentsAreNotSimulated() {
        assertThat(mvc.get().uri("/api/v1/payments/mock/3ds?paymentId=1")).hasStatus(404);
        assertThat(mvc.post().uri("/api/v1/payments/mock/3ds").param("paymentId", "1"))
                .hasStatus(404);
    }

    @Test
    void noCrossOriginAccessUnlessConfigured() {
        assertThat(mvc.get().uri("/actuator/health").header(HttpHeaders.ORIGIN, "http://localhost:5173"))
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }
}
