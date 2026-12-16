package com.kovan.shop.payment.application;

import com.kovan.shop.payment.infrastructure.PaymentRef;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Asks the provider for the result of payments whose charge was left open: a timeout, a crash, a review by the provider
 * (spec F4 §5.5). Never charges a card. Each payment is on its own: one that fails is logged and tried again by the next
 * run. Several instances of the application may run it at the same time, {@link PaymentSettlement} settles once.
 */
@Component
public class PaymentReconciliation {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliation.class);

    static final int BATCH_SIZE = 100;

    /** Longer than the provider's answer to the charge may take, so that the two do not overlap as a rule. */
    private static final Duration ASK_AFTER = Duration.ofMinutes(1);

    private static final Duration ALARM_AFTER = Duration.ofHours(1);

    private static final UUID BEFORE_ALL = new UUID(0, 0);

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final PaymentSettlement settlement;
    private final Clock clock;

    PaymentReconciliation(
            PaymentRepository payments, PaymentGateway gateway, PaymentSettlement settlement, Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.settlement = settlement;
        this.clock = clock;
    }

    /** Every payment that has been open for a minute is asked for once. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void run() {
        Instant now = clock.instant();
        UUID last = BEFORE_ALL;
        List<PaymentRef> batch;
        do {
            // Goes on after the last id, like ReservationExpiry: payments that stay open must not hide others.
            batch = payments.findAuthorizing(gateway.provider(), now.minus(ASK_AFTER), last, Limit.of(BATCH_SIZE));
            for (PaymentRef payment : batch) {
                if (!settle(payment)
                        && payment.authorizingAt().plus(ALARM_AFTER).isBefore(now)) {
                    log.error(
                            "Payment {}: result open since {}; has to be looked at",
                            payment.conversationId(),
                            payment.authorizingAt());
                }
                last = payment.id();
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private boolean settle(PaymentRef payment) {
        try {
            return settlement.settle(payment, gateway.retrieve(payment.conversationId(), payment.providerPaymentId()));
        } catch (RuntimeException ex) {
            log.error("Payment {} could not be settled; the next run tries again", payment.conversationId(), ex);
            return false;
        }
    }
}
