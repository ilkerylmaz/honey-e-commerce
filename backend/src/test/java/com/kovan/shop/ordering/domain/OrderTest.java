package com.kovan.shop.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.PaidCard;
import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.ordering.RefundPurpose;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

/** What may happen to an order (spec F4 §6, F5 §5.2); acceptance criteria F4 14 and 16 and F5 1 and 2 rest on it. */
class OrderTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private static final Instant LATE = NOW.plus(Duration.ofHours(1));

    private final UUID userId = UUID.randomUUID();

    @Test
    void anUnpaidOrderCanBeCancelledOrExpire() {
        Order cancelled = order();
        assertThat(cancelled.paymentState()).isEqualTo(PaymentState.AWAITING);
        cancelled.cancelUnpaid(OrderStatusReason.CUSTOMER, userId, NOW);
        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.paymentState()).isEqualTo(PaymentState.CLOSED);

        Order expired = order();
        expired.expire(NOW);
        assertThat(expired.getStatus()).isEqualTo(OrderStatus.EXPIRED);
        assertThat(expired.paymentState()).isEqualTo(PaymentState.CLOSED);
    }

    @Test
    void anOrderBeingPaidStaysAsItIs() {
        Order order = order();
        ReflectionTestUtils.setField(order, "captureStartedAt", NOW);

        assertThat(order.paymentState()).isEqualTo(PaymentState.PROCESSING);
        assertRefused("PAYMENT_IN_PROGRESS", () -> order.cancelUnpaid(OrderStatusReason.REPLACED, userId, NOW));
        assertRefused("PAYMENT_IN_PROGRESS", () -> order.expire(NOW));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    /** Also where the state machine knows the way: cancelling a paid order needs a refund, which comes in phase 5. */
    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "PENDING_PAYMENT")
    void anyOtherOrderIsRefused(OrderStatus status) {
        Order order = order();
        ReflectionTestUtils.setField(order, "status", status);

        assertRefused("ORDER_INVALID_TRANSITION", () -> order.cancelUnpaid(OrderStatusReason.CUSTOMER, userId, NOW));
        assertRefused("ORDER_INVALID_TRANSITION", () -> order.expire(NOW));
        assertThat(order.getStatus()).isEqualTo(status);
    }

    @ParameterizedTest
    @EnumSource(names = {"PAID", "PREPARING", "SHIPPED", "DELIVERED", "CANCELLED", "REFUNDED"})
    void aPaidOrderSaysSoWhateverComesNext(OrderStatus status) {
        Order order = order();
        ReflectionTestUtils.setField(order, "status", status);
        ReflectionTestUtils.setField(order, "paidAt", NOW);

        assertThat(order.paymentState()).isEqualTo(PaymentState.PAID);
    }

    @Test
    void payingAnOrder() {
        Order order = order();
        order.beginPayment(NOW);
        assertThat(order.startCapture(NOW)).isTrue();
        assertThat(order.paymentState()).isEqualTo(PaymentState.PROCESSING);

        // The bank may take its time.
        order.markPaid(new PaidCard("0008", "VISA"), LATE);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.paymentState()).isEqualTo(PaymentState.PAID);
        assertThat(order.getPaidAt()).isEqualTo(LATE);
        assertThat(order.getPaidCardLast4()).isEqualTo("0008");
    }

    @Test
    void aFailedPaymentLeavesTheOrderAsItWas() {
        Order order = order();
        order.startCapture(NOW);

        order.paymentFailed(PaymentFailure.CARD_DECLINED);

        assertThat(order.paymentState()).isEqualTo(PaymentState.AWAITING);
        assertThat(order.getLastPaymentFailure()).isEqualTo(PaymentFailure.CARD_DECLINED);
        order.beginPayment(NOW);
        assertThat(order.getLastPaymentFailure()).isNull();
        order.expire(LATE);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXPIRED);
    }

    /** The last moment counts; the expiry job takes the order right after it. */
    @Test
    void theTimeToPayIsLimited() {
        Instant last = NOW.plus(Duration.ofMinutes(15));
        assertThat(order().startCapture(last)).isTrue();
        assertThat(order().startCapture(last.plusNanos(1))).isFalse();
        assertRefused("ORDER_NOT_PAYABLE", () -> order().beginPayment(last.plusNanos(1)));
    }

    @Test
    void onlyOnePaymentAtATime() {
        Order order = order();
        order.startCapture(NOW);

        assertThat(order.startCapture(NOW)).isFalse();
        assertRefused("PAYMENT_IN_PROGRESS", () -> order.beginPayment(NOW));
        assertRefused("PAYMENT_IN_PROGRESS", () -> order.beginPayment(LATE));
    }

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "PENDING_PAYMENT")
    void anyOtherOrderIsNotPayable(OrderStatus status) {
        Order order = order();
        ReflectionTestUtils.setField(order, "status", status);

        assertRefused("ORDER_NOT_PAYABLE", () -> order.beginPayment(NOW));
        assertThat(order.startCapture(NOW)).isFalse();
        order.paymentFailed(PaymentFailure.THREEDS_FAILED);
        assertThat(order.getLastPaymentFailure()).isNull();
    }

    @Test
    void anOrderNobodyIsPayingCannotBecomePaid() {
        assertThatIllegalStateException().isThrownBy(() -> order().markPaid(new PaidCard("0008", null), NOW));
    }

    @Test
    void aPaidOrderTravelsToItsCustomer() {
        UUID admin = UUID.randomUUID();
        Order order = order();
        order.startCapture(NOW);
        order.markPaid(new PaidCard("0008", null), NOW);

        order.prepare(admin, NOW);
        order.ship(new Shipment("Kargo", "1"), admin, LATE);
        order.correctShipment(new Shipment(null, "2"));
        assertThat(order.getShipment()).isEqualTo(new Shipment(null, "2"));
        assertThat(order.getShippedAt()).isEqualTo(LATE);
        assertThat(order.getDeliveredAt()).isNull();
        order.deliver(admin, LATE);

        assertThat(order.getDeliveredAt()).isEqualTo(LATE);
        assertThat(order.getHistory())
                .extracting(OrderStatusChange::getTo, OrderStatusChange::actor)
                .containsExactly(
                        tuple(OrderStatus.PENDING_PAYMENT, OrderActor.CUSTOMER),
                        tuple(OrderStatus.PAID, OrderActor.SYSTEM),
                        tuple(OrderStatus.PREPARING, OrderActor.ADMIN),
                        tuple(OrderStatus.SHIPPED, OrderActor.ADMIN),
                        tuple(OrderStatus.DELIVERED, OrderActor.ADMIN));
        assertRefused("ORDER_INVALID_TRANSITION", () -> order.correctShipment(new Shipment(null, null)));
    }

    /** Spec F5, criterion 2. */
    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void noStepIsSkippedOrRepeated(OrderStatus status) {
        Order order = order();
        ReflectionTestUtils.setField(order, "status", status);
        Shipment shipment = new Shipment("Kargo", "1");

        if (status != OrderStatus.PAID) {
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.prepare(userId, NOW));
        }
        if (status != OrderStatus.PREPARING) {
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.ship(shipment, userId, NOW));
        }
        if (status != OrderStatus.SHIPPED) {
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.correctShipment(shipment));
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.deliver(userId, NOW));
        }
        assertThat(order.getStatus()).isEqualTo(status);
        assertThat(order.getHistory()).hasSize(1);
        assertThat(order.getShipment()).isEqualTo(new Shipment(null, null));
        assertThat(order.getShippedAt()).isNull();
        assertThat(order.getDeliveredAt()).isNull();
    }

    /** Only an admin ships or cancels a paid order, also if it is their own. */
    @Test
    void anAdminMayBeTheCustomer() {
        Order order = paid();

        order.prepare(userId, NOW);

        assertThat(order.getHistory().getLast().actor()).isEqualTo(OrderActor.ADMIN);

        order.startRefund(RefundPurpose.CANCELLATION, NOW);
        order.finishRefund(userId, NOW);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getHistory().getLast().actor()).isEqualTo(OrderActor.ADMIN);
    }

    private Order paid() {
        Order order = order();
        order.startCapture(NOW);
        order.markPaid(new PaidCard("0008", "MASTER_CARD"), NOW);
        return order;
    }

    private Order delivered() {
        Order order = paid();
        order.prepare(userId, NOW);
        order.ship(new Shipment(null, null), userId, NOW);
        order.deliver(userId, NOW);
        return order;
    }

    /** A paid order does not move while its money may be on its way back (spec F5 §5.3). */
    @Test
    void anOrderBeingRefundedStaysAsItIs() {
        Order order = paid();
        order.startRefund(RefundPurpose.CANCELLATION, NOW);

        assertThat(order.isRefundOpen()).isTrue();
        assertRefused("REFUND_IN_PROGRESS", () -> order.prepare(userId, NOW));
        assertRefused("REFUND_IN_PROGRESS", () -> order.startRefund(RefundPurpose.CANCELLATION, NOW));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);

        order.refundFailed();
        order.prepare(userId, NOW);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
        assertThat(order.getRefundedAt()).isNull();
    }

    @Test
    void theMoneyWentBack() {
        Order cancelled = paid();
        cancelled.startRefund(RefundPurpose.CANCELLATION, NOW);
        cancelled.finishRefund(userId, LATE);
        Order returned = delivered();
        returned.startRefund(RefundPurpose.RETURN, NOW);
        returned.finishRefund(userId, LATE);

        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(returned.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        for (Order order : List.of(cancelled, returned)) {
            assertThat(order.getRefundedAt()).isEqualTo(LATE);
            assertThat(order.isRefundOpen()).isFalse();
            assertThat(order.paymentState()).isEqualTo(PaymentState.PAID);
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.startRefund(RefundPurpose.CANCELLATION, NOW));
            assertRefused("ORDER_INVALID_TRANSITION", () -> order.startRefund(RefundPurpose.RETURN, NOW));
        }
    }

    @Test
    void onlyAStartedRefundEnds() {
        assertThatIllegalStateException().isThrownBy(() -> paid().finishRefund(userId, NOW));
        assertThatIllegalStateException().isThrownBy(() -> paid().refundFailed());
    }

    /** Cancelled before the parcel leaves, returned after it has arrived, and nothing while it is on its way. */
    @Test
    void thePurposeHasToFitTheOrder() {
        Order shipped = paid();
        shipped.prepare(userId, NOW);
        shipped.ship(new Shipment(null, null), userId, NOW);

        assertRefused("ORDER_INVALID_TRANSITION", () -> order().startRefund(RefundPurpose.CANCELLATION, NOW));
        assertRefused("ORDER_INVALID_TRANSITION", () -> paid().startRefund(RefundPurpose.RETURN, NOW));
        assertRefused("ORDER_INVALID_TRANSITION", () -> delivered().startRefund(RefundPurpose.CANCELLATION, NOW));
        for (RefundPurpose purpose : RefundPurpose.values()) {
            assertRefused("ORDER_INVALID_TRANSITION", () -> shipped.startRefund(purpose, NOW));
        }
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatExceptionOfType(DomainException.class)
                .isThrownBy(action::run)
                .satisfies(ex -> assertThat(ex.code()).isEqualTo(code))
                .satisfies(ex -> assertThat(ex.status().value()).isEqualTo(409));
    }

    private Order order() {
        OrderAddress address = new OrderAddress("Ada", "+905551112233", "Rize", "Çayeli", "Sokak 1", null);
        List<PurchasableLine> lines = List.of(OrderTotalsTest.line("10.00", 1, 1));
        return new Order(
                new Order.Placement(
                        "KV-2026-000001",
                        userId,
                        address,
                        address,
                        null,
                        UUID.randomUUID(),
                        "0".repeat(64),
                        NOW,
                        NOW.plus(Duration.ofMinutes(15))),
                lines,
                OrderTotals.of(lines, new BigDecimal("49.00"), 20));
    }
}
