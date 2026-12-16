package com.kovan.shop.catalog.infrastructure;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relative stock changes by orders. Plain SQL: the database checks and changes the stock in one statement, and the
 * caller's persistence context is neither flushed nor cleared.
 */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class StockRepository {

    private final JdbcClient jdbc;

    StockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Also raises the version, so that an admin who read the old stock gets 409 CONCURRENT_MODIFICATION instead of
     * overwriting this change.
     *
     * @return false if there is no such variant or it has too little stock; nothing is changed then
     */
    public boolean change(UUID variantId, int change, Instant now) {
        return jdbc.sql("""
                        UPDATE shop.product_variants
                        SET stock_quantity = stock_quantity + :change, version = version + 1, updated_at = :now
                        WHERE id = :id AND stock_quantity + :change >= 0
                        """)
                        .param("id", variantId)
                        .param("change", change)
                        .param("now", now.atOffset(ZoneOffset.UTC))
                        .update()
                == 1;
    }
}
