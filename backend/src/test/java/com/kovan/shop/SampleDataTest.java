package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.kovan.shop.payment.TestPaymentConfiguration;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The sample accounts, orders and payments of spec F6 §9, seen through the API with the accounts the README names. Not an
 * {@link IntegrationTest}: it fills its database, which the other tests share.
 */
@SpringBootTest(properties = {"app.seed.catalog=true", "app.seed.orders=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = SampleDataTest.LocalProfile.class)
@Import({
    TestClockConfiguration.class,
    TestMailConfiguration.class,
    TestStorageConfiguration.class,
    TestPaymentConfiguration.class
})
@DirtiesContext
class SampleDataTest {

    /** The components of the local profile without its settings file, which reads the developer's .env. */
    static class LocalProfile implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            context.getEnvironment().addActiveProfile("local");
        }
    }

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(IntegrationTest.POSTGRES.getDockerImageName());

    static {
        POSTGRES.start();
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RecordingMailSender mails;

    @Autowired
    private ConfigurableApplicationContext context;

    @Test
    void theAdminSeesAMonthOfSales() throws Exception {
        String admin = signIn("yonetici@kovan.example", "kovan-ornek-yonetici");

        String dashboard = get("/api/v1/admin/dashboard", admin);

        assertThat(JsonPath.<Integer>read(dashboard, "$.periods.last30Days.orderCount"))
                .isGreaterThan(20);
        assertThat(JsonPath.<Integer>read(dashboard, "$.attention.toPrepare")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(dashboard, "$.attention.toShip")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(dashboard, "$.attention.openRefunds")).isZero();
        assertThat(JsonPath.<List<?>>read(dashboard, "$.topVariants")).hasSize(5);
        assertThat(JsonPath.<List<?>>read(dashboard, "$.recentOrders")).hasSize(10);
    }

    @Test
    void theCustomerSeesOrdersInDifferentStates() throws Exception {
        String customer = signIn("deniz@kovan.example", "kovan-ornek-musteri");

        String orders = get("/api/v1/orders", customer);

        assertThat(JsonPath.<List<String>>read(orders, "$.content[*].status"))
                .containsExactly("PAID", "SHIPPED", "DELIVERED", "REFUNDED", "DELIVERED");
    }

    @Test
    void everyPaidOrderHasItsPaymentAndEveryRefundedOneItsRefund() {
        assertThat(count("""
                        FROM shop.orders o LEFT JOIN shop.payments p ON p.order_id = o.id AND p.status = 'SUCCEEDED'
                        WHERE (o.paid_at IS NULL) <> (p.id IS NULL) OR p.amount <> o.grand_total""")).isZero();
        assertThat(count("""
                        FROM shop.payments p WHERE p.amount <>
                            (SELECT sum(t.paid_price) FROM shop.payment_transactions t WHERE t.payment_id = p.id)""")).isZero();
        assertThat(count("""
                        FROM shop.orders o JOIN shop.payments p ON p.order_id = o.id
                        LEFT JOIN shop.refunds r ON r.payment_id = p.id AND r.status = 'SUCCEEDED'
                        WHERE (o.refunded_at IS NULL) <> (r.id IS NULL)""")).isZero();
        assertThat(count("FROM shop.refunds")).isEqualTo(2);
    }

    @Test
    void nothingHappensInTheFuture() {
        assertThat(count("FROM shop.order_status_history WHERE created_at > now()"))
                .isZero();
        assertThat(count("FROM shop.refunds WHERE completed_at > now()")).isZero();
    }

    @Test
    void aSecondStartAddsNothingAndNobodyGetsMail() {
        Map<String, Object> before = totals();

        context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], context, Duration.ZERO));

        assertThat(totals()).isEqualTo(before).containsEntry("orders", 30L).containsEntry("users", 7L);
        assertThat(mails.sentTo("deniz@kovan.example")).isEmpty();
    }

    private Map<String, Object> totals() {
        return jdbc.sql("""
                        SELECT (SELECT count(*) FROM shop.users) AS users, (SELECT count(*) FROM shop.orders) AS orders,
                               (SELECT count(*) FROM shop.payments) AS payments""").query().singleRow();
    }

    private long count(String fromAndWhere) {
        return jdbc.sql("SELECT count(*) " + fromAndWhere).query(Long.class).single();
    }

    private String signIn(String email, String password) throws UnsupportedEncodingException {
        var response = mvc.post()
                .uri("/api/v1/auth/login")
                .header("X-Requested-With", "XMLHttpRequest")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .exchange();
        assertThat(response).hasStatusOk();
        return JsonPath.read(response.getResponse().getContentAsString(), "$.accessToken");
    }

    private String get(String path, String token) throws UnsupportedEncodingException {
        var response =
                mvc.get().uri(path).header("Authorization", "Bearer " + token).exchange();
        assertThat(response).hasStatusOk();
        return response.getResponse().getContentAsString();
    }
}
