package com.kovan.shop.cart.infrastructure;

import com.kovan.shop.cart.domain.ShippingRule;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The settings an admin may change (spec F3 §4, F5 §5.7). Amounts are stored as JSON strings. */
@Repository
public class StoreSettingRepository {

    static final String FLAT_FEE = "shipping.flat_fee";
    static final String FREE_THRESHOLD = "shipping.free_threshold";

    private static final String SELECT = """
            SELECT key, value #>> '{}' AS amount FROM shop.store_settings WHERE key IN (:keys)
            """;

    private final JdbcClient jdbc;

    StoreSettingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @throws IllegalStateException a setting is missing; V9 seeds both */
    public ShippingRule shippingRule() {
        return read(SELECT);
    }

    /** Like {@link #shippingRule}, but nobody else changes the settings until the transaction ends. */
    public ShippingRule lockShippingRule() {
        // In one order, so that two admins cannot wait for each other.
        return read(SELECT + " ORDER BY key FOR UPDATE");
    }

    /** Needs {@link #lockShippingRule} before. */
    public void save(ShippingRule rule, UUID admin, Instant now) {
        save(FLAT_FEE, rule.flatFee(), admin, now);
        save(FREE_THRESHOLD, rule.freeThreshold(), admin, now);
    }

    private void save(String key, BigDecimal amount, UUID admin, Instant now) {
        jdbc.sql("""
                        UPDATE shop.store_settings
                        SET value = to_jsonb(CAST(:amount AS text)), updated_by = :admin, updated_at = :now
                        WHERE key = :key
                        """)
                .param("amount", amount.toPlainString())
                .param("admin", admin)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("key", key)
                .update();
    }

    private ShippingRule read(String sql) {
        Map<String, String> values = new HashMap<>();
        jdbc.sql(sql).param("keys", List.of(FLAT_FEE, FREE_THRESHOLD)).query(rs -> {
            values.put(rs.getString("key"), rs.getString("amount"));
        });
        return new ShippingRule(amount(values, FLAT_FEE), amount(values, FREE_THRESHOLD));
    }

    private static BigDecimal amount(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null) {
            throw new IllegalStateException("Store setting " + key + " is missing");
        }
        return new BigDecimal(value);
    }
}
