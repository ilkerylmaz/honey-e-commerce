package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.payment.TestPaymentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Criterion 17 of spec F6. Not an {@link IntegrationTest}: it stops its database, which the other tests share. The short
 * timeout is how long a request waits for a connection (30 s by default).
 */
@SpringBootTest(properties = "spring.datasource.hikari.connection-timeout=1000")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({
    TestClockConfiguration.class,
    TestMailConfiguration.class,
    TestStorageConfiguration.class,
    TestPaymentConfiguration.class
})
@DirtiesContext
class DatabaseOutageTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(IntegrationTest.POSTGRES.getDockerImageName());

    static {
        POSTGRES.start();
    }

    @Autowired
    private MockMvcTester mvc;

    @Test
    void withoutItsDatabaseTheShopIsAliveButNotReady() {
        assertHealth("readiness", 200, "UP");
        assertHealth("liveness", 200, "UP");

        POSTGRES.stop();

        assertHealth("readiness", 503, "DOWN");
        assertHealth("liveness", 200, "UP");
    }

    private void assertHealth(String probe, int httpStatus, String status) {
        assertThat(mvc.get().uri("/actuator/health/" + probe))
                .hasStatus(httpStatus)
                .bodyJson()
                .isStrictlyEqualTo("{\"status\":\"" + status + "\"}");
    }
}
