package com.kovan.shop.audit.infrastructure;

import java.net.InetAddress;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** The log of admin actions. Rows are only added; the database refuses anything else (V13). */
@Repository
public class AuditLogRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLogRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** @param entityLabel may be null, like {@code ip} */
    @Transactional(propagation = Propagation.MANDATORY)
    public void insert(
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            String entityLabel,
            Map<String, Object> before,
            Map<String, Object> after,
            InetAddress ip,
            Instant createdAt) {
        jdbc.sql("""
                        INSERT INTO shop.audit_logs (actor_user_id, action, entity_type, entity_id, entity_label,
                                                     before, after, ip, created_at)
                        VALUES (:actor, :action, :entityType, :entityId, :entityLabel,
                                CAST(:before AS jsonb), CAST(:after AS jsonb), CAST(:ip AS inet), :createdAt)
                        """)
                .param("actor", actorUserId)
                .param("action", action)
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("entityLabel", entityLabel, Types.VARCHAR)
                .param("before", json.writeValueAsString(before))
                .param("after", json.writeValueAsString(after))
                .param("ip", ip == null ? null : ip.getHostAddress(), Types.VARCHAR)
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update();
    }
}
