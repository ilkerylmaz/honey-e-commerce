package com.kovan.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.AsyncTasks;
import com.kovan.shop.RecordingMailSender;
import com.kovan.shop.RecordingMailSender.RecordedMail;
import com.kovan.shop.common.infrastructure.events.EventPublicationMaintenance;
import com.kovan.shop.ordering.OrderPaid;
import com.kovan.shop.payment.application.PaymentReconciliation;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.modulith.events.config.StalenessProperties;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The mail about a paid order and the stored event behind it (spec F4 §8). Acceptance criterion 23, and the mail of
 * criterion 1.
 */
@ExtendWith(OutputCaptureExtension.class)
class OrderConfirmationMailTest extends PaymentApiTest {

    @Autowired
    private RecordingMailSender mails;

    @Autowired
    private AsyncTasks tasks;

    @Autowired
    private EventPublicationMaintenance maintenance;

    @Autowired
    private EventPublicationRegistry registry;

    @Autowired
    private StalenessProperties staleness;

    @Autowired
    private PaymentReconciliation reconciliation;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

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

    // --- steps ---

    private String paidOrder() {
        String number = order();
        pay(number, GOOD_CARD, RIGHT_CODE);
        tasks.awaitIdle();
        assertThat(status(number)).isEqualTo("PAID");
        return number;
    }

    private String paidWhileTheMailServerIsDown() {
        // SMTP errors often quote the address.
        mails.failWith(new MailSendException("550 5.1.1 <" + email + ">: Recipient address rejected"));
        String number = paidOrder();
        assertThat(publications(number)).containsExactly("FAILED");
        assertThat(sent()).isEmpty();
        return number;
    }

    private void retry() {
        maintenance.retryFailed();
        tasks.awaitIdle();
    }

    private List<RecordedMail> sent() {
        tasks.awaitIdle();
        return mails.sentTo(email);
    }

    /** The states of the order's stored events. */
    private List<String> publications(String number) {
        return jdbc.sql("""
                        SELECT p.status FROM shop.event_publication p
                        JOIN shop.orders o ON p.serialized_event::jsonb ->> 'orderId' = o.id::text
                        WHERE o.order_number = :number
                        """).param("number", number).query(String.class).list();
    }

    private void updatePublication(String number, String assignment) {
        int rows = jdbc.sql("""
                        UPDATE shop.event_publication p SET %s FROM shop.orders o
                        WHERE p.serialized_event::jsonb ->> 'orderId' = o.id::text AND o.order_number = :number
                        """.formatted(assignment)).param("number", number).update();
        assertThat(rows).isOne();
    }

    // --- the mail ---

    @Test
    void paidOrderIsConfirmedOnce() {
        String number = paidOrder();

        assertThat(sent()).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Siparişinizi aldık: " + number);
            for (String part : List.of(mail.text(), mail.html())) {
                assertThat(part)
                        .contains("Merhaba Ada,")
                        .contains("Sipariş no: " + number)
                        .contains("Kestane Balı (250 g · Cam)", "2 adet × ₺100,00", "₺200,00", "₺49,00", "₺249,00")
                        .contains("Ada Arı", "Çiçek Sokak No 1", "53200")
                        .contains("http://localhost:5173/hesabim/siparisler/" + number);
            }
        });
        assertThat(publications(number)).containsExactly("COMPLETED");

        retry();
        assertThat(sent()).hasSize(1);
    }

    @Test
    void orderPaidByTheReconciliationIsConfirmed() {
        String number = order();
        String paymentId = started(number, GOOD_CARD);
        gateway.loseAnswer(number + "-1");
        callback(bankAnswer(paymentId, RIGHT_CODE));
        assertThat(sent()).isEmpty();

        clock.advance(Duration.ofMinutes(2));
        reconciliation.run();

        assertThat(sent()).hasSize(1);
    }

    @Test
    void declinedPaymentIsNotConfirmed() {
        String number = order();
        pay(number, NO_FUNDS_CARD, RIGHT_CODE);

        assertThat(sent()).isEmpty();
        assertThat(publications(number)).isEmpty();
    }

    // --- failures ---

    /** Criterion 23. */
    @Test
    void mailIsSentWhenTheMailServerIsBack() {
        String number = paidWhileTheMailServerIsDown();

        retry();
        assertThat(sent()).isEmpty();
        assertThat(publications(number)).containsExactly("FAILED");

        mails.reset();
        retry();
        assertThat(sent()).hasSize(1);
        assertThat(publications(number)).containsExactly("COMPLETED");

        retry();
        assertThat(sent()).hasSize(1);
    }

    @Test
    void addressIsNeitherLoggedNorStoredWithTheEvent(CapturedOutput output) {
        String number = paidWhileTheMailServerIsDown();

        assertThat(output.getAll())
                .contains("Mail ORDER_CONFIRMATION not sent: " + MailSendException.class.getName())
                .doesNotContain(email)
                .doesNotContain("Recipient address rejected");
        assertThat(jdbc.sql("""
                        SELECT to_jsonb(p)::text FROM shop.event_publication p
                        JOIN shop.orders o ON p.serialized_event::jsonb ->> 'orderId' = o.id::text
                        WHERE o.order_number = :number
                        """).param("number", number).query(String.class).single())
                .doesNotContain("@");
    }

    /** The application stopped after the commit: nobody marked the event as failed. */
    @Test
    void mailInterruptedByAShutdownIsSentLater() {
        String number = paidWhileTheMailServerIsDown();
        mails.reset();
        updatePublication(number, "status = 'PROCESSING'");

        clock.advance(Duration.ofMinutes(14));
        registry.markStalePublicationsFailed(staleness);
        retry();
        assertThat(sent()).as("could still be on its way").isEmpty();

        clock.advance(Duration.ofMinutes(2));
        registry.markStalePublicationsFailed(staleness);
        retry();
        assertThat(sent()).hasSize(1);
    }

    @Test
    void mailThatFailsForDaysIsGivenUpAndStaysVisible() {
        String number = paidWhileTheMailServerIsDown();
        updatePublication(number, "completion_attempts = 864");

        retry();
        assertThat(publications(number)).containsExactly("ABANDONED");

        mails.reset();
        retry();
        clock.advance(Duration.ofDays(30));
        maintenance.deleteCompleted();
        assertThat(sent()).isEmpty();
        assertThat(publications(number)).containsExactly("ABANDONED");
    }

    @Test
    void eventIsStoredOnlyIfThePaymentIs() {
        UUID orderId = UUID.randomUUID();

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new OrderPaid(orderId));
            assertThat(stored(orderId)).isOne();
            status.setRollbackOnly();
        });

        assertThat(stored(orderId)).isZero();
    }

    private int stored(UUID orderId) {
        return jdbc.sql("SELECT count(*) FROM shop.event_publication WHERE serialized_event LIKE :id")
                .param("id", "%" + orderId + "%")
                .query(Integer.class)
                .single();
    }

    // --- accounts ---

    @Test
    void deletedAccountGetsNoMail() {
        String number = paidWhileTheMailServerIsDown();
        jdbc.sql("""
                        UPDATE shop.users SET status = 'DELETED', deleted_at = now(), email = 'deleted:' || id,
                               first_name = NULL, last_name = NULL, phone = NULL
                        WHERE id = :id
                        """).param("id", buyer.id()).update();
        mails.reset();

        retry();

        assertThat(publications(number)).containsExactly("COMPLETED");
        assertThat(sent()).isEmpty();
        assertThat(mails.sentTo("deleted:" + buyer.id())).isEmpty();
    }

    /** The order is paid all the same. */
    @Test
    void bannedAccountGetsItsMail() {
        paidWhileTheMailServerIsDown();
        jdbc.sql("UPDATE shop.users SET status = 'BANNED' WHERE id = :id")
                .param("id", buyer.id())
                .update();
        mails.reset();

        retry();

        assertThat(sent()).hasSize(1);
    }

    // --- cleaning up ---

    @Test
    void completedEventsAreDeletedAfterAWeek() {
        String number = paidOrder();

        clock.advance(Duration.ofDays(6));
        maintenance.deleteCompleted();
        assertThat(publications(number)).containsExactly("COMPLETED");

        clock.advance(Duration.ofDays(2));
        maintenance.deleteCompleted();
        assertThat(publications(number)).isEmpty();
    }
}
