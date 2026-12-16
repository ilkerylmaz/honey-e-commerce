package com.kovan.shop;

import com.kovan.shop.payment.TestPaymentConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class of integration tests: the full application against a real Postgres. One container is shared by the whole
 * test run and removed by Testcontainers when the JVM exits, so tests must not assume an empty database. The clock is a
 * {@link MutableClock}; a test that moves it resets it afterwards. Mails go to a {@link RecordingMailSender}, files to
 * an {@link InMemoryFileStorage}; payments are simulated ({@link TestPaymentConfiguration}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({
    TestClockConfiguration.class,
    TestMailConfiguration.class,
    TestStorageConfiguration.class,
    TestPaymentConfiguration.class
})
public abstract class IntegrationTest {

    /** Keep the tag in sync with docker-compose.yml. */
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine3.24");

    static {
        POSTGRES.start();
    }
}
