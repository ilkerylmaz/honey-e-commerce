package com.kovan.shop.audit.infrastructure;

import com.kovan.shop.audit.domain.AuditLog;
import com.kovan.shop.audit.domain.AuditLogFilter;
import com.kovan.shop.common.domain.ShopTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** The list of admin actions: one statement for the page and one for the total, whatever the page size. */
@Repository
public class AuditLogQueries {

    private static final TypeReference<Map<String, Object>> FIELDS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLogQueries(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Newest first. */
    public Page<AuditLog> find(AuditLogFilter filter, Pageable page) {
        Map<String, Object> params = new HashMap<>();
        String where = where(filter, params);
        long total = jdbc.sql("SELECT count(*) FROM shop.audit_logs l" + where)
                .params(params)
                .query(Long.class)
                .single();
        params.put("limit", page.getPageSize());
        params.put("offset", page.getOffset());
        List<AuditLog> content = jdbc.sql(
                        """
                        SELECT l.id, l.created_at, l.actor_user_id, l.action, l.entity_type, l.entity_id, l.entity_label,
                               l.before::text AS before, l.after::text AS after, host(l.ip) AS ip
                        FROM shop.audit_logs l""" + where + "\nORDER BY l.created_at DESC, l.id LIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, row) -> log(rs))
                .list();
        return new PageImpl<>(content, page, total);
    }

    private AuditLog log(ResultSet rs) throws SQLException {
        return new AuditLog(
                rs.getObject("id", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("actor_user_id", UUID.class),
                rs.getString("action"),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                rs.getString("entity_label"),
                json.readValue(rs.getString("before"), FIELDS),
                json.readValue(rs.getString("after"), FIELDS),
                rs.getString("ip"));
    }

    private static String where(AuditLogFilter filter, Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        if (filter.entityType() != null) {
            conditions.add("l.entity_type = :entityType");
            params.put("entityType", filter.entityType());
        }
        if (filter.entityId() != null) {
            conditions.add("l.entity_id = :entityId");
            params.put("entityId", filter.entityId());
        }
        if (filter.action() != null) {
            conditions.add("l.action = :action");
            params.put("action", filter.action());
        }
        if (filter.actorUserId() != null) {
            conditions.add("l.actor_user_id = :actor");
            params.put("actor", filter.actorUserId());
        }
        if (filter.from() != null) {
            conditions.add("l.created_at >= :from");
            params.put("from", ShopTime.startOf(filter.from()));
        }
        if (filter.to() != null) {
            conditions.add("l.created_at < :until");
            params.put("until", ShopTime.endOf(filter.to()));
        }
        return conditions.isEmpty() ? "" : "\nWHERE " + String.join("\n  AND ", conditions);
    }
}
