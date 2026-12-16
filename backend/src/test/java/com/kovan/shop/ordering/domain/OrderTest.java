package com.kovan.shop.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.common.domain.DomainException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

/** What may happen to an unpaid order (spec F4 §6); acceptance criteria 14 and 16 rest on it. */
class OrderTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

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
