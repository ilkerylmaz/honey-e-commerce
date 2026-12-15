package com.kovan.shop.cart.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The favorite products of each user. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class FavoriteRepository {

    private final JdbcClient jdbc;

    FavoriteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Lets one addition per user through at a time, until the transaction ends. There is no row to lock: the user row
     * belongs to identity, and a user without favorites has none here.
     */
    public void lockAdditions(UUID userId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", "favorites:" + userId)
                .query((rs, row) -> true)
                .single();
    }

    /** Newest first. */
    public List<UUID> productIds(UUID userId) {
        return jdbc.sql("""
                        SELECT product_id FROM shop.favorites
                        WHERE user_id = :userId ORDER BY created_at DESC, product_id
                        """).param("userId", userId).query(UUID.class).list();
    }

    public void insert(UUID userId, UUID productId, Instant now) {
        jdbc.sql("""
                        INSERT INTO shop.favorites (user_id, product_id, created_at)
                        VALUES (:userId, :productId, :now)
                        """)
                .param("userId", userId)
                .param("productId", productId)
                .param("now", CartRepository.timestamp(now))
                .update();
    }

    public void delete(UUID userId, UUID productId) {
        jdbc.sql("DELETE FROM shop.favorites WHERE user_id = :userId AND product_id = :productId")
                .param("userId", userId)
                .param("productId", productId)
                .update();
    }

    /** Account deletion. */
    public int deleteOfUser(UUID userId) {
        return jdbc.sql("DELETE FROM shop.favorites WHERE user_id = :userId")
                .param("userId", userId)
                .update();
    }
}
