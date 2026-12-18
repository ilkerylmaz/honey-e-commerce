package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.catalog.StatementCounter;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * The admin's list of accounts (spec F5 §5.4). The database holds the accounts of other tests too, so the queries here
 * ask for the mark that only the accounts of one test have in their e-mail.
 */
@Import(StatementCounter.Config.class)
class AdminUserListTest extends AuthApiTest {

    private static final String USERS = "/api/v1/admin/users";

    private final String mark = "m" + UUID.randomUUID().toString().replace("-", "");
    private int count;
    private String token;

    @BeforeEach
    void signIn() {
        token = activeAdminSession().accessToken();
    }

    @Test
    void newestFirstInPages() {
        UUID first = user("Ada", "Arı", "ACTIVE", "CUSTOMER");
        UUID second = user(null, null, "PENDING_VERIFICATION", "CUSTOMER");
        UUID third = user("Can", "Bal", "ACTIVE", "ADMIN", "CUSTOMER");

        JsonNode page = list("&size=2");

        assertThat(ids(page)).containsExactly(third, second);
        assertThat(page.path("page").path("totalElements").asInt()).isEqualTo(3);
        assertThat(ids(list("&size=2&page=1"))).containsExactly(first);
        assertThat(list("").path("page").path("size").asInt()).isEqualTo(20);
        JsonNode user = page.path("content").get(0);
        assertThat(user.path("firstName").asString()).isEqualTo("Can");
        assertThat(user.path("lastName").asString()).isEqualTo("Bal");
        assertThat(user.path("email").asString()).contains(mark);
        assertThat(user.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(user.path("roles").valueStream().map(JsonNode::asString)).containsExactly("ADMIN", "CUSTOMER");
        assertThat(user.path("createdAt").asString()).isNotEmpty();
    }

    @Test
    void filtersWorkTogether() {
        UUID customer = user("Ada", "Arı", "ACTIVE", "CUSTOMER");
        UUID banned = user("Can", "Bal", "BANNED", "CUSTOMER");
        UUID admin = user("Ece", "Petek", "ACTIVE", "ADMIN");
        UUID bannedAdmin = user("Efe", "Polen", "BANNED", "ADMIN");

        assertThat(ids(list("&status=BANNED"))).containsExactly(bannedAdmin, banned);
        assertThat(ids(list("&role=ADMIN"))).containsExactly(bannedAdmin, admin);
        assertThat(ids(list("&role=ADMIN&status=ACTIVE"))).containsExactly(admin);
        assertThat(ids(list("&role=&status="))).containsExactly(bannedAdmin, admin, banned, customer);
        assertThat(ids(list("&role=SUPPORT"))).isEmpty();
    }

    /** What is left in the e-mail column is no address: it is neither searched nor shown. */
    @Test
    void deletedAccountsComeOnlyIfAskedFor() {
        UUID deleted = user("Ada", mark, "ACTIVE", "CUSTOMER");
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", deleted)
                .update();

        assertThat(ids(list(""))).isEmpty();
        JsonNode found = list("&status=DELETED");
        assertThat(ids(found)).containsExactly(deleted);
        assertThat(found.path("content").get(0).path("email").asString("")).isEmpty();
        assertThat(ids(search("q=" + encoded(mark + "@") + "&status=DELETED"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"IŞIK", "ışık", "isik", "ayse isik", "AYŞE IŞIK", "şe ış"})
    void aNameIsFoundWithoutItsAccents(String q) {
        UUID user = user("Ayşe", "Işık", "ACTIVE", "CUSTOMER");

        assertThat(ids(search("size=100&q=" + encoded(q)))).contains(user);
    }

    @Test
    void wildcardsAreLettersAndCaseDoesNotMatter() {
        UUID user = user("Ada", "Arı", "ACTIVE", "CUSTOMER");

        assertThat(ids(search("q=" + mark.toUpperCase(Locale.ROOT)))).containsExactly(user);
        assertThat(ids(search("q=" + encoded("%" + mark)))).isEmpty();
        assertThat(ids(search("q=" + encoded(mark.substring(0, 20) + "_")))).isEmpty();
        assertThat(ids(search("q=" + encoded("%%")))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"q=a", "status=NONE", "size=101", "size=0", "page=-1", "role=admin"})
    void badFiltersAreRefused(String query) {
        assertProblem(get(query), 400, "VALIDATION_FAILED");
    }

    @Test
    void costsTheSameForAnyNumberOfAccounts() {
        user("Ada", "Arı", "ACTIVE", "CUSTOMER");
        int one = StatementCounter.count(() -> list(""));
        for (int i = 0; i < 5; i++) {
            user("Ada", "Arı", "ACTIVE", "ADMIN", "CUSTOMER");
        }

        assertThat(StatementCounter.count(() -> list(""))).isEqualTo(one).isEqualTo(2);
    }

    /** A second newer than the one before. */
    private UUID user(String firstName, String lastName, String status, String... roles) {
        count++;
        UUID id = jdbc.sql("""
                        INSERT INTO shop.users (email, password_hash, first_name, last_name, status, created_at, updated_at)
                        VALUES (:email, 'x', :firstName, :lastName, :status, now() + make_interval(secs => :n), now())
                        RETURNING id
                        """)
                .param("email", count + "-" + mark + "@example.com")
                .param("firstName", firstName)
                .param("lastName", lastName)
                .param("status", status)
                .param("n", count)
                .query(UUID.class)
                .single();
        jdbc.sql("INSERT INTO shop.user_roles (user_id, role_id) SELECT :id, id FROM shop.roles WHERE code IN (:roles)")
                .param("id", id)
                .param("roles", List.of(roles))
                .update();
        return id;
    }

    private MvcTestResult get(String query) {
        return mvc.get()
                .uri(URI.create(USERS + "?" + query))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    /** Among the accounts of this test. */
    private JsonNode list(String query) {
        return search("q=" + mark + query);
    }

    private JsonNode search(String query) {
        MvcTestResult result = get(query);
        assertThat(result).hasStatusOk();
        return body(result);
    }

    private static List<UUID> ids(JsonNode page) {
        return page.path("content")
                .valueStream()
                .map(user -> UUID.fromString(user.path("id").asString()))
                .toList();
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
