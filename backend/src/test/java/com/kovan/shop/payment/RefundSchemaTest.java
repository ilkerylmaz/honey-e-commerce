package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

/** V15: the rules the database enforces whatever the code does. */
class RefundSchemaTest extends RefundApiTest {

    /** With its items, the first one unclear. */
    private String openRefund() {
        String number = delivered(paid(GOOD_CARD));
        nextDay();
        gateway.onRefund(number + "-R1", TIMEOUT);
        ok(refund(number, false));
        return number;
    }

    private void change(String table, String change, String number) {
        jdbc.sql("UPDATE shop." + table + " SET " + change
                        + """
                         WHERE %s IN (SELECT r.id FROM shop.refunds r JOIN shop.payments p ON p.id = r.payment_id
                                      WHERE p.conversation_id = :id)
                        """.formatted(table.equals("refunds") ? "id" : "refund_id"))
                .param("id", number + "-1")
                .update();
    }

    @Test
    void tablesHaveRowLevelSecurityAndNoPolicy() {
        List<String> tables = List.of("refunds", "refund_items");

        assertThat(jdbc.sql("""
                        SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relrowsecurity AND c.relname IN (:tables)
                          AND NOT EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid)
                        """).param("tables", tables).query(String.class).list())
                .containsExactlyInAnyOrderElementsOf(tables);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            refunds      | refunds_refund_no_ck    | refund_no = 0
            refunds      | refunds_purpose_ck      | purpose = 'OTHER'
            refunds      | refunds_method_ck       | method = 'CASH'
            refunds      | refunds_amount_ck       | amount = 0
            refunds      | refunds_status_ck       | status = 'LOST', completed_at = now()
            refunds      | refunds_restock_ck      | purpose = 'CANCELLATION'
            refunds      | refunds_failure_code_ck | failure_code = 'REFUSED'
            refunds      | refunds_failure_code_ck | status = 'FAILED', completed_at = now()
            refunds      | refunds_completed_at_ck | completed_at = now()
            refunds      | refunds_completed_at_ck | status = 'SUCCEEDED'
            refunds      | refunds_resolved_by_ck  | resolved_by = created_by
            refund_items | refund_items_amount_ck  | amount = 0
            refund_items | refund_items_status_ck  | status = 'LOST'
            """)
    void refusesImpossibleRefunds(String table, String constraint, String change) {
        String number = openRefund();

        assertThatThrownBy(() -> change(table, change, number))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    /** Whatever goes wrong in the code: the same money does not go back twice. */
    @Test
    void refusesASecondRefundOfThePayment() {
        String number = openRefund();

        assertThatThrownBy(() -> jdbc.sql("""
                                INSERT INTO shop.refunds (payment_id, refund_no, purpose, method, amount, status,
                                                          restock, reason, created_by, created_at, last_request_at)
                                SELECT payment_id, 2, purpose, method, amount, status, restock, reason, created_by,
                                       now(), now()
                                FROM shop.refunds WHERE payment_id = (
                                    SELECT id FROM shop.payments WHERE conversation_id = :id)
                                """).param("id", number + "-1").update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("refunds_active_payment_id_uk");
    }
}
