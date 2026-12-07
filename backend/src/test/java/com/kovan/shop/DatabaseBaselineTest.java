package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class DatabaseBaselineTest extends IntegrationTest {

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void baselineMigrationIsRecordedInTheShopSchema() {
        assertThat(jdbc.sql("SELECT version FROM shop.flyway_schema_history WHERE success AND version IS NOT NULL")
                        .query(String.class)
                        .list())
                .contains("1");
    }

    @Test
    void nothingIsCreatedInThePublicSchema() {
        assertThat(jdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public'")
                        .query(String.class)
                        .list())
                .isEmpty();
    }

    /** Guards every future migration (ADR-0002). */
    @Test
    void everyTableHasRowLevelSecurityAndNoPolicy() {
        assertThat(jdbc.sql("""
                        SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relkind IN ('r', 'p') AND NOT c.relrowsecurity
                        """).query(String.class).list()).isEmpty();
        assertThat(jdbc.sql("SELECT policyname FROM pg_policies WHERE schemaname = 'shop'")
                        .query(String.class)
                        .list())
                .isEmpty();
    }

    @Test
    void hibernateUsesTheShopSchemaAndDoesNotManageIt() {
        assertThat(entityManagerFactory.getProperties())
                .containsEntry("hibernate.default_schema", "shop")
                .containsEntry("hibernate.hbm2ddl.auto", "validate");
    }
}
