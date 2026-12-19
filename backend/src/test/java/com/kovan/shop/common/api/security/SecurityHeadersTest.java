package com.kovan.shop.common.api.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.TestProbeController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The headers of the API's answers (spec F6 §6.2). */
class SecurityHeadersTest extends IntegrationTest {

    private static final String CSP = "Content-Security-Policy";
    private static final String REFERRER_POLICY = "Referrer-Policy";

    @Autowired
    private MockMvcTester mvc;

    /** Errors too, whether a controller or a security filter answers. */
    @ParameterizedTest
    @CsvSource({
        "/api/v1/categories, 200",
        "/actuator/health, 200",
        "/api/v1/products/there-is-none, 404",
        TestProbeController.AUTHENTICATED + ", 401"
    })
    void dataIsNoPage(String uri, int status) {
        assertThat(mvc.get().uri(uri).exchange())
                .hasStatus(status)
                .hasHeader(REFERRER_POLICY, "no-referrer")
                .hasHeader("X-Content-Type-Options", "nosniff")
                .hasHeader("X-Frame-Options", "DENY")
                .hasHeader(CSP, "default-src 'none'; frame-ancestors 'none'");
    }

    @Test
    void anotherOriginIsRefusedWithTheSameHeaders() {
        assertThat(mvc.get()
                        .uri("/api/v1/categories")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .exchange())
                .hasStatus(403)
                .hasHeader(CSP, "default-src 'none'; frame-ancestors 'none'");
    }

    /** They run scripts of their own: the policy would break them. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/payments/mock/3ds?paymentId=1", "/swagger-ui/index.html"})
    void pagesWithScriptsHaveNoPolicy(String uri) {
        MvcTestResult page = mvc.get().uri(uri).exchange();

        assertThat(page).hasContentTypeCompatibleWith("text/html").doesNotContainHeader(CSP);
        assertThat(page).hasHeader("X-Content-Type-Options", "nosniff").hasHeader("X-Frame-Options", "DENY");
    }
}
