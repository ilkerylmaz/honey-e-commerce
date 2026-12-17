package com.kovan.shop.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.TestUsers;
import com.kovan.shop.common.domain.AdminAction;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;

/** Any module's admin action is logged with the change or not at all (spec F5 §5.5, criterion 25). */
class AuditTrailTest extends IntegrationTest {

    private enum Did {
        THING_CHANGED
    }

    private enum Kind {
        THING
    }

    /** An action of a module the audit module has never heard of. */
    private record ThingAction(
            UUID actorUserId, UUID entityId, String entityLabel, Map<String, Object> before, Map<String, Object> after)
            implements AdminAction {

        @Override
        public Did action() {
            return Did.THING_CHANGED;
        }

        @Override
        public Kind entityType() {
            return Kind.THING;
        }
    }

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    private final UUID thing = UUID.randomUUID();
    private UUID admin;

    @BeforeEach
    void insertAdmin() {
        // MockMvc's test support binds a request to the test's thread; these actions come from none.
        RequestContextHolder.resetRequestAttributes();
        admin = TestUsers.insert(jdbc);
    }

    private void publish(UUID actor, String label, Map<String, Object> before, Map<String, Object> after) {
        transaction.executeWithoutResult(
                status -> events.publishEvent(new ThingAction(actor, thing, label, before, after)));
    }

    private List<Map<String, Object>> logs() {
        return jdbc.sql("""
                        SELECT actor_user_id, action, entity_type, entity_label, before::text AS before,
                               after::text AS after, ip::text AS ip
                        FROM shop.audit_logs WHERE entity_id = :id
                        """).param("id", thing).query().listOfRows();
    }

    @Test
    void storesOnlyWhatChanged() {
        publish(
                admin,
                "Şey",
                Map.of("same", 1, "price", "10.00", "gone", true),
                Map.of("same", 1, "price", "12.00", "added", List.of("a", "b")));

        assertThat(logs()).singleElement().satisfies(log -> {
            assertThat(log)
                    .containsEntry("actor_user_id", admin)
                    .containsEntry("action", "THING_CHANGED")
                    .containsEntry("entity_type", "THING")
                    .containsEntry("entity_label", "Şey")
                    // Not done by a request.
                    .containsEntry("ip", null);
            assertThat(log.get("before")).isEqualTo("{\"gone\": true, \"price\": \"10.00\"}");
            assertThat(log.get("after")).isEqualTo("{\"added\": [\"a\", \"b\"], \"price\": \"12.00\"}");
        });
    }

    @Test
    void nothingChangedIsNotStored() {
        publish(admin, null, Map.of("price", "10.00"), Map.of("price", "10.00"));

        assertThat(logs()).isEmpty();
    }

    @Test
    void aLongLabelIsCutAndNoneIsFine() {
        publish(admin, "🍯".repeat(201), Map.of(), Map.of("a", 1));
        publish(admin, null, Map.of("a", 1), Map.of());

        assertThat(logs()).extracting(log -> log.get("entity_label")).containsExactlyInAnyOrder("🍯".repeat(200), null);
    }

    @Test
    void anUndoneChangeLeavesNoLog() {
        transaction.executeWithoutResult(status -> {
            events.publishEvent(new ThingAction(admin, thing, null, Map.of(), Map.of("a", 1)));
            status.setRollbackOnly();
        });

        assertThat(logs()).isEmpty();
    }

    /** The actor does not exist, so the log cannot be stored. */
    @Test
    void aChangeThatCannotBeLoggedIsUndone() {
        UUID other = UUID.randomUUID();

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    TestUsers.insert(jdbc, other);
                    events.publishEvent(new ThingAction(UUID.randomUUID(), thing, null, Map.of(), Map.of("a", 1)));
                }))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(jdbc.sql("SELECT count(*) FROM shop.users WHERE id = :id")
                        .param("id", other)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void needsTheTransactionOfTheChange() {
        assertThatThrownBy(() -> events.publishEvent(new ThingAction(admin, thing, null, Map.of(), Map.of("a", 1))))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE shop.audit_logs SET action = 'X'",
                "DELETE FROM shop.audit_logs",
                "TRUNCATE shop.audit_logs"
            })
    void theLogIsAppendOnly(String statement) {
        publish(admin, null, Map.of(), Map.of("a", 1));

        assertThatThrownBy(() -> jdbc.sql(statement).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThat(logs()).hasSize(1);
    }

    @Test
    void tableHasRowLevelSecurityAndNoPolicy() {
        assertThat(jdbc.sql("""
                        SELECT c.relrowsecurity AND NOT EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid)
                        FROM pg_class c WHERE c.oid = 'shop.audit_logs'::regclass
                        """).query(Boolean.class).single()).isTrue();
    }
}
