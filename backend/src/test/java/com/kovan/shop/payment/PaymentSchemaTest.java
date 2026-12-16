package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

/** V11: the rules the database enforces whatever the code does. */
class PaymentSchemaTest extends PaymentApiTest {

    @Test
    void tablesHaveRowLevelSecurityAndNoPolicy() {
        List<String> tables = List.of("payments", "payment_transactions");

        assertThat(jdbc.sql("""
                        SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'shop' AND c.relrowsecurity AND c.relname IN (:tables)
                          AND NOT EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid)
                        """).param("tables", tables).query(String.class).list())
                .containsExactlyInAnyOrderElementsOf(tables);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            payments_provider_ck            | provider = 'PAYPAL'
            payments_status_ck              | status = 'LOST'
            payments_amount_ck              | amount = 0
            payments_currency_ck            | currency = 'USD'
            payments_attempt_no_ck          | attempt_no = 0
            payments_card_last4_ck          | card_last4 = '12a4'
            payments_provider_payment_id_ck | provider_payment_id = NULL
            payments_authorizing_at_ck      | authorizing_at = now()
            payments_authorizing_at_ck      | status = 'AUTHORIZING'
            payments_completed_at_ck        | completed_at = now()
            payments_completed_at_ck        | status = 'SUCCEEDED', authorizing_at = now()
            payments_failure_code_ck        | failure_code = 'CARD_DECLINED'
            payments_failure_code_ck        | status = 'FAILED', completed_at = now()
            """)
    void refusesImpossiblePayments(String constraint, String change) {
        String number = order();
        started(number, GOOD_CARD);

        assertThatThrownBy(() -> jdbc.sql("UPDATE shop.payments SET " + change + " WHERE conversation_id = :id")
                        .param("id", number + "-1")
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    /** Whatever goes wrong in the code: no second charge for an order. */
    @Test
    void refusesToChargeAnOrderTwice() {
        String number = order();
        pay(number, NO_FUNDS_CARD, RIGHT_CODE);
        pay(number, GOOD_CARD, RIGHT_CODE);

        assertThatThrownBy(() -> jdbc.sql("""
                                UPDATE shop.payments SET status = 'AUTHORIZING', completed_at = NULL, failure_code = NULL
                                WHERE conversation_id = :id
                                """).param("id", number + "-1").update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("payments_charging_order_id_uk");
    }
}
