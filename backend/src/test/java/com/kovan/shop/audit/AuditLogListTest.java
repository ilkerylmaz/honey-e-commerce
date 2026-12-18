package com.kovan.shop.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.StatementCounter;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.ordering.OrderingApiTest;
import java.net.URI;
import java.util.List;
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
 * The list of what admins changed (spec F5 §5.5). Acceptance criterion 28. The database holds the logs of other tests
 * too, and nobody can delete them, so the queries here name the admin or the entity.
 */
@Import(StatementCounter.Config.class)
class AuditLogListTest extends OrderingApiTest {

    private static final String LOGS = "/api/v1/admin/audit-logs";
    private static final String NOON = "2026-03-10T09:00:00Z";

    private final UUID thing = UUID.randomUUID();
    private UUID admin;

    @BeforeEach
    void createAdmin() {
        admin = newAdmin();
    }

    @Test
    void newestFirstInPages() {
        UUID first = log("2026-03-10T09:00:00Z");
        UUID second = log("2026-03-10T09:00:01Z");
        UUID third = log("2026-03-10T09:00:02Z");

        JsonNode page = list("&size=2");

        assertThat(ids(page)).containsExactly(third, second);
        assertThat(page.path("page").path("totalElements").asInt()).isEqualTo(3);
        assertThat(ids(list("&size=2&page=1"))).containsExactly(first);
        assertThat(list("").path("page").path("size").asInt()).isEqualTo(20);
    }

    @Test
    void aLogSaysWhoChangedWhatAndFromWhere() {
        jdbc.sql("""
                        INSERT INTO shop.audit_logs (actor_user_id, action, entity_type, entity_id, entity_label, before,
                                                     after, ip, created_at)
                        VALUES (:admin, 'THING_CHANGED', 'THING', :thing, 'Şey',
                                '{"price": "10.00", "tags": ["a", "b"]}',
                                '{"price": "12.50", "count": 3, "open": true}',
                                CAST('2001:db8::1' AS inet), CAST(:at AS timestamptz))
                        """)
                .param("admin", admin)
                .param("thing", thing)
                .param("at", NOON)
                .update();

        JsonNode log = list("").path("content").get(0);

        assertThat(log.path("createdAt").asString()).isEqualTo(NOON);
        assertThat(log.path("actorUserId").asString()).isEqualTo(admin.toString());
        assertThat(log.path("actorEmail").asString()).isEqualTo(email(admin));
        assertThat(log.path("action").asString()).isEqualTo("THING_CHANGED");
        assertThat(log.path("entityType").asString()).isEqualTo("THING");
        assertThat(log.path("entityId").asString()).isEqualTo(thing.toString());
        assertThat(log.path("entityLabel").asString()).isEqualTo("Şey");
        assertThat(log.path("before")).isEqualTo(json.readTree("{\"price\":\"10.00\",\"tags\":[\"a\",\"b\"]}"));
        assertThat(log.path("after")).isEqualTo(json.readTree("{\"count\":3,\"open\":true,\"price\":\"12.50\"}"));
        assertThat(log.path("ip").asString()).isEqualTo("2001:db8::1");
    }

    @Test
    void whatIsNotKnownIsMissing() {
        log(NOON);

        JsonNode log = list("").path("content").get(0);

        assertThat(log.hasNonNull("entityLabel")).isFalse();
        assertThat(log.hasNonNull("ip")).isFalse();
        assertThat(log.path("before").isObject()).isTrue();
        assertThat(log.path("before")).isEmpty();
    }

    /** What admins did stays; their address goes with the account. */
    @Test
    void aDeletedAdminHasNoEmail() {
        UUID deleted = newAdmin();
        log(admin, "THING_CHANGED", "THING", thing, "2026-03-10T09:00:00Z");
        log(deleted, "THING_CHANGED", "THING", thing, "2026-03-10T09:00:01Z");
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", deleted)
                .update();

        JsonNode logs = search("entityId=" + thing).path("content");

        assertThat(logs.get(0).path("actorUserId").asString()).isEqualTo(deleted.toString());
        assertThat(logs.get(0).hasNonNull("actorEmail")).isFalse();
        assertThat(logs.get(1).path("actorEmail").asString()).isEqualTo(email(admin));
    }

    @Test
    void filtersWorkTogether() {
        UUID otherThing = UUID.randomUUID();
        UUID match = log(admin, "THING_CHANGED", "THING", thing, "2026-03-10T09:00:00Z");
        UUID otherAction = log(admin, "THING_DELETED", "THING", thing, "2026-03-10T09:00:01Z");
        UUID otherEntity = log(admin, "THING_CHANGED", "THING", otherThing, "2026-03-10T09:00:02Z");
        UUID otherType = log(admin, "THING_CHANGED", "GADGET", thing, "2026-03-10T09:00:03Z");
        UUID otherAdmin = log(newAdmin(), "THING_CHANGED", "THING", thing, "2026-03-10T09:00:04Z");
        UUID otherDay = log(admin, "THING_CHANGED", "THING", thing, "2026-03-12T09:00:00Z");

        assertThat(ids(list(""))).containsExactly(otherDay, otherType, otherEntity, otherAction, match);
        assertThat(ids(list("&action=THING_DELETED"))).containsExactly(otherAction);
        assertThat(ids(list("&entityType=GADGET"))).containsExactly(otherType);
        assertThat(ids(list("&entityId=" + otherThing))).containsExactly(otherEntity);
        assertThat(ids(search("entityType=THING&entityId=" + thing)))
                .containsExactly(otherDay, otherAdmin, otherAction, match);
        assertThat(ids(list("&action=THING_CHANGED&entityType=THING&entityId=" + thing + "&to=2026-03-10")))
                .containsExactly(match);
        assertThat(ids(list("&action=&entityType=&entityId=&from=&to="))).hasSize(5);
    }

    /** The names belong to the modules that log; one that nobody uses yet is no mistake. */
    @Test
    void anUnknownNameFindsNothing() {
        log(NOON);

        assertThat(ids(list("&action=THING_LOST"))).isEmpty();
        assertThat(ids(list("&entityType=V2_THING"))).isEmpty();
    }

    /** Istanbul is three hours ahead of UTC. */
    @Test
    void daysAreThoseOfIstanbul() {
        UUID before = log("2026-03-09T20:59:59.999999Z");
        UUID first = log("2026-03-09T21:00:00Z");
        UUID last = log("2026-03-10T20:59:59.999999Z");
        UUID after = log("2026-03-10T21:00:00Z");

        assertThat(ids(list("&from=2026-03-10&to=2026-03-10"))).containsExactly(last, first);
        assertThat(ids(list("&from=2026-03-10"))).containsExactly(after, last, first);
        assertThat(ids(list("&to=2026-03-10"))).containsExactly(last, first, before);
        assertThat(ids(list("&from=2026-03-11&to=2026-03-10"))).isEmpty();
        assertThat(ids(list("&from=-999999999-01-01&to=%2B999999999-12-31"))).hasSize(4);
    }

    @Test
    void refusesWhatItCannotUnderstand() {
        assertFieldErrors(
                get("?size=101&page=-1&action=order%27&entityType=order"),
                tuple("size", "Max"),
                tuple("page", "Min"),
                tuple("action", "Pattern"),
                tuple("entityType", "Pattern"));
        assertFieldErrors(get("?action=" + "A".repeat(61)), tuple("action", "Size"));
        assertFieldErrors(get("?action=A%00"), tuple("action", "Pattern"));
        for (String query : List.of("entityId=1", "actorUserId=x", "from=10.03.2026", "to=2026-02-30", "page=1001")) {
            assertProblem(get("?" + query), 400, "VALIDATION_FAILED");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "order:manage", "dashboard:read"})
    void onlyForThoseWhoMayReadTheLog(String permission) {
        String token = permission.isEmpty() ? token(buyer.id()) : token(admin, permission);

        assertProblem(get(token, ""), 403, "AUTH_ACCESS_DENIED");
        assertProblem(mvc.get().uri(LOGS).exchange(), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void costsTheSameForAnyNumberOfLogsAndAdmins() {
        log(NOON);
        int one = StatementCounter.count(() -> search("entityId=" + thing));
        for (int i = 0; i < 5; i++) {
            log(newAdmin(), "THING_CHANGED", "THING", thing, NOON);
        }

        assertThat(StatementCounter.count(() -> search("entityId=" + thing)))
                .isEqualTo(one)
                .isEqualTo(3);
    }

    // --- helpers ---

    private UUID log(String at) {
        return log(admin, "THING_CHANGED", "THING", thing, at);
    }

    private UUID log(UUID actor, String action, String entityType, UUID entityId, String at) {
        return jdbc.sql("""
                        INSERT INTO shop.audit_logs (actor_user_id, action, entity_type, entity_id, before, after,
                                                     created_at)
                        VALUES (:actor, :action, :entityType, :entityId, '{}', '{"a": 1}', CAST(:at AS timestamptz))
                        RETURNING id
                        """)
                .param("actor", actor)
                .param("action", action)
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("at", at)
                .query(UUID.class)
                .single();
    }

    private String email(UUID user) {
        return jdbc.sql("SELECT email::text FROM shop.users WHERE id = :id")
                .param("id", user)
                .query(String.class)
                .single();
    }

    /** What this test's admin did. */
    private JsonNode list(String query) {
        return search("actorUserId=" + admin + query);
    }

    private JsonNode search(String query) {
        return ok(get("?" + query));
    }

    private MvcTestResult get(String query) {
        return get(token(admin, Permissions.AUDIT_READ), query);
    }

    private MvcTestResult get(String token, String query) {
        return mvc.get()
                .uri(URI.create(LOGS + query))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    private static List<UUID> ids(JsonNode page) {
        return page.path("content")
                .valueStream()
                .map(log -> UUID.fromString(log.path("id").asString()))
                .toList();
    }
}
