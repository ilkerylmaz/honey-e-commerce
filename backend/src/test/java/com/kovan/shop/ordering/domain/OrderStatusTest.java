package com.kovan.shop.ordering.domain;

import static com.kovan.shop.ordering.domain.OrderStatus.CANCELLED;
import static com.kovan.shop.ordering.domain.OrderStatus.DELIVERED;
import static com.kovan.shop.ordering.domain.OrderStatus.EXPIRED;
import static com.kovan.shop.ordering.domain.OrderStatus.PAID;
import static com.kovan.shop.ordering.domain.OrderStatus.PENDING_PAYMENT;
import static com.kovan.shop.ordering.domain.OrderStatus.PREPARING;
import static com.kovan.shop.ordering.domain.OrderStatus.REFUNDED;
import static com.kovan.shop.ordering.domain.OrderStatus.SHIPPED;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OrderStatusTest {

    /** The table of spec F4 §6, written down a second time on purpose. */
    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PENDING_PAYMENT, Set.of(PAID, EXPIRED, CANCELLED),
            PAID, Set.of(PREPARING, CANCELLED),
            PREPARING, Set.of(SHIPPED, CANCELLED),
            SHIPPED, Set.of(DELIVERED),
            DELIVERED, Set.of(REFUNDED),
            CANCELLED, Set.of(),
            EXPIRED, Set.of(),
            REFUNDED, Set.of());

    @ParameterizedTest
    @EnumSource
    void allowsExactlyTheTransitionsOfTheSpec(OrderStatus from) {
        for (OrderStatus to : OrderStatus.values()) {
            assertThat(from.canTransitionTo(to))
                    .as("%s -> %s", from, to)
                    .isEqualTo(ALLOWED.get(from).contains(to));
        }
    }
}
