package com.kovan.shop.cart.infrastructure;

import com.kovan.shop.cart.domain.ShippingRule;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The settings an admin may change (spec F3 §4). Amounts are stored as JSON strings. */
@Repository
public class StoreSettingRepository {

    static final String FLAT_FEE = "shipping.flat_fee";
    static final String FREE_THRESHOLD = "shipping.free_threshold";

    private final JdbcClient jdbc;

    StoreSettingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @throws IllegalStateException a setting is missing; V9 seeds both */
    public ShippingRule shippingRule() {
        Map<String, String> values = new HashMap<>();
        jdbc.sql("SELECT key, value #>> '{}' AS amount FROM shop.store_settings WHERE key IN (:keys)")
                .param("keys", List.of(FLAT_FEE, FREE_THRESHOLD))
                .query(rs -> {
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
