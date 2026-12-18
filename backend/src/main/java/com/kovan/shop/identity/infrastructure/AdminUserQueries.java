package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.common.infrastructure.persistence.LikePattern;
import com.kovan.shop.identity.domain.AdminUserFilter;
import com.kovan.shop.identity.domain.AdminUserSummary;
import com.kovan.shop.identity.domain.UserStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The admin's list of all accounts (spec F5 §5.4): one statement for the page and one for the total, whatever the page
 * size.
 */
@Repository
public class AdminUserQueries {

    private final JdbcClient jdbc;

    AdminUserQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Newest first. */
    public Page<AdminUserSummary> find(AdminUserFilter filter, Pageable page) {
        Map<String, Object> params = new HashMap<>();
        String where = where(filter, params);
        long total = jdbc.sql("SELECT count(*) FROM shop.users u " + where)
                .params(params)
                .query(Long.class)
                .single();
        params.put("limit", page.getPageSize());
        params.put("offset", page.getOffset());
        List<AdminUserSummary> content = jdbc.sql(
                        """
                        SELECT u.id, u.first_name, u.last_name, u.status, u.created_at,
                               CASE WHEN u.status <> 'DELETED' THEN u.email::text END AS email,
                               ARRAY(SELECT r.code FROM shop.user_roles ur JOIN shop.roles r ON r.id = ur.role_id
                                     WHERE ur.user_id = u.id ORDER BY r.code) AS roles
                        FROM shop.users u
                        """ + where + "\nORDER BY u.created_at DESC, u.id LIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, row) -> new AdminUserSummary(
                        rs.getObject("id", UUID.class),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("email"),
                        UserStatus.valueOf(rs.getString("status")),
                        roles(rs),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
        return new PageImpl<>(content, page, total);
    }

    private static List<String> roles(ResultSet rs) throws SQLException {
        return List.of((String[]) rs.getArray("roles").getArray());
    }

    private static String where(AdminUserFilter filter, Map<String, Object> params) {
        StringBuilder where = new StringBuilder("WHERE ");
        if (filter.status() == null) {
            where.append("u.status <> 'DELETED'");
        } else {
            where.append("u.status = :status");
            params.put("status", filter.status().name());
        }
        if (filter.role() != null) {
            where.append("""

                      AND EXISTS (SELECT 1 FROM shop.user_roles ur JOIN shop.roles r ON r.id = ur.role_id
                                  WHERE ur.user_id = u.id AND r.code = :role)""");
            params.put("role", filter.role());
        }
        if (filter.q() != null) {
            // First and last name as one text, so that a full name is found. Accents are folded as in the list of
            // orders.
            // A deleted account has no e-mail: what the column holds instead is not searched.
            where.append("""

                      AND (shop.immutable_unaccent(lower(concat_ws(' ', u.first_name, u.last_name)))
                              LIKE '%' || shop.immutable_unaccent(lower(:q)) || '%' ESCAPE '!'
                           OR u.status <> 'DELETED' AND shop.immutable_unaccent(lower(u.email::text))
                              LIKE '%' || shop.immutable_unaccent(lower(:q)) || '%' ESCAPE '!')""");
            params.put("q", LikePattern.escape(filter.q()));
        }
        return where.toString();
    }
}
