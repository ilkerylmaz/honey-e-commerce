package com.kovan.shop.ordering.application;

import com.kovan.shop.ordering.domain.Order;
import com.kovan.shop.ordering.infrastructure.OrderRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Closes orders that were not paid in time and gives their stock back (spec F4 §5.6). Each order has its own
 * transaction: one that fails is logged and tried again by the next run, the others do not notice. Several instances of
 * the application may run it at the same time.
 */
@Component
public class ReservationExpiry {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiry.class);

    static final int BATCH_SIZE = 100;

    private static final UUID BEFORE_ALL = new UUID(0, 0);

    private final OrderRepository orders;
    private final OrderClosing closing;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ReservationExpiry(OrderRepository orders, OrderClosing closing, TransactionTemplate transaction, Clock clock) {
        this.orders = orders;
        this.closing = closing;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Every order that is overdue now is tried once. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void run() {
        Instant now = clock.instant();
        int expired = 0;
        UUID last = BEFORE_ALL;
        List<UUID> batch;
        do {
            // Goes on after the last id instead of starting over: orders that fail must not hide the ones behind them.
            batch = orders.findOverdue(now, last, Limit.of(BATCH_SIZE));
            for (UUID id : batch) {
                expired += expire(id, now) ? 1 : 0;
                last = id;
            }
        } while (batch.size() == BATCH_SIZE);
        if (expired > 0) {
            log.info("{} unpaid orders expired", expired);
        }
    }

    private boolean expire(UUID id, Instant now) {
        try {
            return Boolean.TRUE.equals(transaction.execute(status -> {
                if (orders.lockOverdue(id, now).isEmpty()) {
                    return false;
                }
                Order order = orders.findById(id).orElseThrow();
                closing.expire(order);
                return true;
            }));
        } catch (RuntimeException ex) {
            log.error("Order {} could not expire; the next run tries again", id, ex);
            return false;
        }
    }
}
