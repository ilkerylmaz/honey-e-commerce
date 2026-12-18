package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

/** V10, V14, V15: the rules the database enforces whatever the code does. */
class OrderingSchemaTest extends OrderingApiTest {

    private String number;

    @BeforeEach
    void placeOrder() {
        inCart(buyer, variant("100.00", 5), 1);
        number = number(placed(checkout("149.00")));
    }

    @Test
    void tablesHaveRowLevelSecurityAndNoPolicy() {
        List<String> tables = List.of("orders", "order_items", "order_status_history", "legal_acceptances");

        assertThat(jdbc.sql("""
                        SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relrowsecurity AND c.relname IN (:tables)
                          AND NOT EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid)
                        """).param("tables", tables).query(String.class).list())
                .containsExactlyInAnyOrderElementsOf(tables);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            orders_status_ck              | status = 'LOST', paid_at = now()
            orders_currency_ck            | currency = 'USD'
            orders_grand_total_ck         | grand_total = grand_total + 1
            orders_amounts_ck             | tax_total = -1
            orders_shipping_tax_rate_ck   | shipping_tax_rate = 18
            orders_order_number_ck        | order_number = 'KV-1'
            orders_checkout_request_hash_ck | checkout_request_hash = 'x'
            orders_reserved_until_ck      | reserved_until = placed_at
            orders_paid_at_ck             | status = 'PAID'
            orders_paid_at_ck             | paid_at = now()
            orders_cancelled_at_ck        | status = 'CANCELLED'
            orders_cancelled_at_ck        | cancelled_at = now()
            orders_expired_ck             | status = 'EXPIRED', capture_started_at = now()
            orders_paid_card_last4_ck     | paid_card_last4 = '12a4'
            orders_shipment_ck            | shipping_carrier = 'Kargo'
            orders_shipment_ck            | tracking_number = '1'
            orders_shipped_at_ck          | shipped_at = now()
            orders_shipped_at_ck          | status = 'SHIPPED', paid_at = now()
            orders_shipped_at_ck          | status = 'DELIVERED', paid_at = now(), delivered_at = now()
            orders_delivered_at_ck        | delivered_at = now()
            orders_delivered_at_ck        | status = 'DELIVERED', paid_at = now(), shipped_at = now()
            orders_delivered_at_ck        | status = 'REFUNDED', paid_at = now(), shipped_at = now()
            orders_refund_started_at_ck   | refund_started_at = now()
            orders_refunded_at_ck         | refunded_at = now()
            orders_refunded_at_ck         | status = 'CANCELLED', cancelled_at = now(), paid_at = now()
            orders_refunded_at_ck         | status = 'CANCELLED', cancelled_at = now(), refunded_at = now()
            orders_refunded_at_ck         | status = 'REFUNDED', paid_at = now(), shipped_at = now(), delivered_at = now()
            """)
    void refusesImpossibleOrders(String constraint, String change) {
        assertThatThrownBy(() -> jdbc.sql("UPDATE shop.orders SET " + change + " WHERE order_number = :number")
                        .param("number", number)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            order_items_quantity_ck   | quantity = 0, line_total = 0, tax_amount = 0
            order_items_line_total_ck | line_total = line_total + 1
            order_items_tax_amount_ck | tax_amount = line_total + 1
            order_items_tax_rate_ck   | tax_rate = 18
            """)
    void refusesImpossibleLines(String constraint, String change) {
        assertThatThrownBy(() -> jdbc.sql("UPDATE shop.order_items SET " + change
                                + " WHERE order_id = (SELECT id FROM shop.orders WHERE order_number = :number)")
                        .param("number", number)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void refusesASecondUnpaidOrderOfACustomer() {
        markPaid(number);
        placed(checkout("149.00"));

        assertThatThrownBy(() -> jdbc.sql("""
                                UPDATE shop.orders SET status = 'PENDING_PAYMENT', paid_at = NULL
                                WHERE order_number = :number
                                """).param("number", number).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("orders_pending_user_id_uk");
    }
}
