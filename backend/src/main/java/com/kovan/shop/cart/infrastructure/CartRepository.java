package com.kovan.shop.cart.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The stored carts. Plain SQL instead of entities: every use is a lock, an insert, an update or a delete of known rows.
 * A caller locks the cart before it reads the items, so that requests of one user run one after the other.
 */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class CartRepository {

    private final JdbcClient jdbc;

    CartRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param lastMergeId null if no guest cart was merged yet */
    public record CartRow(UUID id, UUID lastMergeId) {}

    public record ItemRow(UUID variantId, int quantity, Instant addedAt) {}

    /** The user's cart, locked until the transaction ends. */
    public Optional<CartRow> lock(UUID userId) {
        return jdbc.sql("SELECT id, last_merge_id FROM shop.carts WHERE user_id = :userId FOR UPDATE")
                .param("userId", userId)
                .query((rs, row) ->
                        new CartRow(rs.getObject("id", UUID.class), rs.getObject("last_merge_id", UUID.class)))
                .optional();
    }

    /** Makes sure the user has a cart; of two concurrent calls one waits for the other. */
    public void createIfMissing(UUID userId, Instant now) {
        jdbc.sql("""
                        INSERT INTO shop.carts (user_id, created_at, updated_at) VALUES (:userId, :now, :now)
                        ON CONFLICT (user_id) DO NOTHING
                        """).param("userId", userId).param("now", timestamp(now)).update();
    }

    /** In the order they were added. */
    public List<ItemRow> items(UUID cartId) {
        return jdbc.sql("""
                        SELECT variant_id, quantity, added_at FROM shop.cart_items
                        WHERE cart_id = :cartId ORDER BY added_at, variant_id
                        """)
                .param("cartId", cartId)
                .query((rs, row) -> new ItemRow(
                        rs.getObject("variant_id", UUID.class),
                        rs.getInt("quantity"),
                        rs.getObject("added_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    public void insertItem(UUID cartId, UUID variantId, int quantity, Instant addedAt, Instant now) {
        jdbc.sql("""
                        INSERT INTO shop.cart_items (cart_id, variant_id, quantity, added_at, updated_at)
                        VALUES (:cartId, :variantId, :quantity, :addedAt, :now)
                        """)
                .param("cartId", cartId)
                .param("variantId", variantId)
                .param("quantity", quantity)
                .param("addedAt", timestamp(addedAt))
                .param("now", timestamp(now))
                .update();
    }

    public void updateQuantity(UUID cartId, UUID variantId, int quantity, Instant now) {
        jdbc.sql("""
                        UPDATE shop.cart_items SET quantity = :quantity, updated_at = :now
                        WHERE cart_id = :cartId AND variant_id = :variantId
                        """)
                .param("cartId", cartId)
                .param("variantId", variantId)
                .param("quantity", quantity)
                .param("now", timestamp(now))
                .update();
    }

    /** @param variantIds at least one */
    public void deleteItems(UUID cartId, Collection<UUID> variantIds) {
        jdbc.sql("DELETE FROM shop.cart_items WHERE cart_id = :cartId AND variant_id IN (:variantIds)")
                .param("cartId", cartId)
                .param("variantIds", variantIds)
                .update();
    }

    public void touch(UUID cartId, Instant now) {
        jdbc.sql("UPDATE shop.carts SET updated_at = :now WHERE id = :cartId")
                .param("cartId", cartId)
                .param("now", timestamp(now))
                .update();
    }

    public void recordMerge(UUID cartId, UUID mergeId) {
        jdbc.sql("UPDATE shop.carts SET last_merge_id = :mergeId WHERE id = :cartId")
                .param("cartId", cartId)
                .param("mergeId", mergeId)
                .update();
    }

    /** Account deletion. The items go with the cart. */
    public int deleteOfUser(UUID userId) {
        return jdbc.sql("DELETE FROM shop.carts WHERE user_id = :userId")
                .param("userId", userId)
                .update();
    }

    static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
