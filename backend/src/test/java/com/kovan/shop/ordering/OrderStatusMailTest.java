package com.kovan.shop.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.AsyncTasks;
import com.kovan.shop.RecordingMailSender;
import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.common.infrastructure.events.EventPublicationMaintenance;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;

/**
 * The mails about a parcel (spec F5 §8). Part of acceptance criteria 1 and 4. How stored events are kept and tried again
 * is tested with the order confirmation (OrderConfirmationMailTest).
 */
class OrderStatusMailTest extends AdminOrderApiTest {

    @Autowired
    private RecordingMailSender mails;

    @Autowired
    private AsyncTasks tasks;

    @Autowired
    private EventPublicationMaintenance maintenance;

    private String email;

    @BeforeEach
    void readEmail() {
        email = jdbc.sql("SELECT email::text FROM shop.users WHERE id = :id")
                .param("id", buyer.id())
                .query(String.class)
                .single();
    }

    @AfterEach
    void repairMailServer() {
        tasks.awaitIdle();
        mails.reset();
    }

    private List<RecordedMail> sent() {
        tasks.awaitIdle();
        return mails.sentTo(email);
    }

    @Test
    void theCustomerHearsOfShippingAndDeliveryOnce() {
        String number = paidOrder();
        ok(step(number, "preparation"));
        assertThat(sent()).isEmpty();

        ok(ship(number, shipment("Arı Kargo", "TR 123")));
        assertThat(sent()).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Siparişiniz kargoya verildi: " + number);
            for (String part : List.of(mail.text(), mail.html())) {
                assertThat(part)
                        .contains("Merhaba Ada,", "Kargo firması: Arı Kargo", "Takip numarası: TR 123")
                        .contains("http://localhost:5173/hesabim/siparisler/" + number);
            }
        });

        // A correction is not worth a mail, and neither is a refused request.
        ok(correct(number, shipment("Arı Kargo", "TR 124")));
        assertProblem(ship(number, NO_SHIPMENT), 409, "ORDER_INVALID_TRANSITION");
        assertThat(sent()).hasSize(1);

        ok(step(number, "delivery"));
        assertThat(sent())
                .extracting(RecordedMail::subject)
                .containsExactly("Siparişiniz kargoya verildi: " + number, "Siparişiniz teslim edildi: " + number);
    }

    /** Both mails wait for the mail server; each still says what its event was about. */
    @Test
    void lateMailsAreNotLostNorMixedUp() {
        mails.failWith(new MailSendException("down"));
        String number = shippedOrder(NO_SHIPMENT);
        ok(step(number, "delivery"));
        assertThat(sent()).isEmpty();

        mails.reset();
        maintenance.retryFailed();

        assertThat(sent())
                .extracting(RecordedMail::subject)
                .containsExactlyInAnyOrder(
                        "Siparişiniz kargoya verildi: " + number, "Siparişiniz teslim edildi: " + number);
        maintenance.retryFailed();
        assertThat(sent()).hasSize(2);
    }

    @Test
    void aDeletedAccountGetsNoMail() {
        String number = paidOrder();
        jdbc.sql("UPDATE shop.users SET status = 'DELETED', deleted_at = now() WHERE id = :id")
                .param("id", buyer.id())
                .update();

        ok(step(number, "preparation"));
        ok(ship(number, NO_SHIPMENT));

        assertThat(sent()).isEmpty();
        assertThat(jdbc.sql("""
                        SELECT p.status FROM shop.event_publication p
                        JOIN shop.orders o ON p.serialized_event::jsonb ->> 'orderId' = o.id::text
                        WHERE o.order_number = :number
                        """).param("number", number).query(String.class).list())
                .containsExactly("COMPLETED");
    }
}
