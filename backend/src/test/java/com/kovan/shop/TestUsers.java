package com.kovan.shop;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** User rows for tests that only need the account behind a token to exist, e.g. because the audit log refers to it. */
public final class TestUsers {

    private TestUsers() {}

    public static UUID insert(JdbcClient jdbc) {
        UUID id = UUID.randomUUID();
        insert(jdbc, id);
        return id;
    }

    public static void insert(JdbcClient jdbc, UUID id) {
        jdbc.sql("""
                        INSERT INTO shop.users (id, email, password_hash, status, created_at, updated_at)
                        VALUES (:id, :email, 'x', 'ACTIVE', now(), now())
                        """)
                .param("id", id)
                .param("email", "user-" + id + "@example.com")
                .update();
    }

    /** With the role, for writes that ask the database whether the admin still is one. */
    public static UUID insertAdmin(JdbcClient jdbc) {
        UUID id = UUID.randomUUID();
        insertAdmin(jdbc, id);
        return id;
    }

    public static void insertAdmin(JdbcClient jdbc, UUID id) {
        insert(jdbc, id);
        jdbc.sql("INSERT INTO shop.user_roles (user_id, role_id) SELECT :id, id FROM shop.roles WHERE code = 'ADMIN'")
                .param("id", id)
                .update();
    }

    public static void ban(JdbcClient jdbc, UUID id) {
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", id)
                .update();
    }

    public static void removeRoles(JdbcClient jdbc, UUID id) {
        jdbc.sql("DELETE FROM shop.user_roles WHERE user_id = :id")
                .param("id", id)
                .update();
    }
}
