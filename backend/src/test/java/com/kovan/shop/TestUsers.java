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
}
