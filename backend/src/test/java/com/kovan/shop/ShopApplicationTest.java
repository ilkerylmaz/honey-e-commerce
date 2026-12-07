package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShopApplicationTest {

    private static final String FRONTEND = "http://localhost:5173";

    @Autowired
    private MockMvcTester mvc;

    @Test
    void healthIsUpAndHidesDetails() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.status", status -> assertThat(status).isEqualTo("UP"))
                .doesNotHavePath("$.components");
    }

    @Test
    void frontendDevServerMayReadHealth() {
        assertThat(mvc.get().uri("/actuator/health").header(HttpHeaders.ORIGIN, FRONTEND))
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND);
    }

    @Test
    void otherOriginsAreRejected() {
        assertThat(mvc.get().uri("/actuator/health").header(HttpHeaders.ORIGIN, "http://evil.example"))
                .hasStatus(403)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator", "/actuator/env", "/actuator/beans", "/actuator/info", "/actuator/heapdump"})
    void onlyHealthIsExposed(String path) {
        assertThat(mvc.get().uri(path))
                .hasStatus(404)
                .bodyJson()
                .hasPathSatisfying("$.code", code -> assertThat(code).isEqualTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void openApiDocumentIsGenerated() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatusOk().bodyJson().hasPath("$.openapi");
    }
}
