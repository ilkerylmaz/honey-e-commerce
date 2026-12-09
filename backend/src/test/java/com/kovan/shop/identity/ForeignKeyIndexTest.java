package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.IntegrationTest;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Spec §4: "Her FK için index". An index whose leading columns are the FK columns, or a primary key / unique one. */
class ForeignKeyIndexTest extends IntegrationTest {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void everyForeignKeyInTheShopSchemaHasAnIndexOnItsColumns() {
        List<Map<String, Object>> foreignKeys = jdbc.sql("""
                        SELECT c.conrelid AS rel, c.conrelid::regclass::text AS tbl, c.conname,
                               array_to_string(c.conkey, ' ') AS cols
                        FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace
                        WHERE c.contype = 'f' AND n.nspname = 'shop'
                        """).query().listOfRows();
        assertThat(foreignKeys).as("foreign keys").hasSizeGreaterThan(10);

        List<String> unindexed = foreignKeys.stream()
                .filter(fk -> !indexed((Long) fk.get("rel"), (String) fk.get("cols")))
                .map(fk -> fk.get("tbl") + "." + fk.get("conname"))
                .toList();

        assertThat(unindexed).as("foreign keys without an index").isEmpty();
    }

    private boolean indexed(long relation, String foreignKeyColumns) {
        Set<String> wanted = Set.of(foreignKeyColumns.split(" "));
        return jdbc.sql("""
                        SELECT i.indkey::text FROM pg_index i
                        WHERE i.indrelid = :rel AND i.indisvalid AND i.indpred IS NULL
                        """).param("rel", relation).query(String.class).list().stream()
                .anyMatch(key -> {
                    String[] columns = key.split(" ");
                    return columns.length >= wanted.size()
                            && Arrays.stream(columns)
                                    .limit(wanted.size())
                                    .collect(Collectors.toSet())
                                    .equals(wanted);
                });
    }
}
