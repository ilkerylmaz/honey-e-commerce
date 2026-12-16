package com.kovan.shop.payment.application;

import com.kovan.shop.ordering.OrderingApi;
import com.kovan.shop.ordering.PaidCard;
import com.kovan.shop.payment.application.CaptureResult.Captured;
import com.kovan.shop.payment.domain.FailureCode;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentStatus;
import com.kovan.shop.payment.infrastructure.PaymentRef;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Turns the provider's answer about charging a card into the state of payment and order, in one transaction (spec F4
 * §5.5). Only a clear answer changes anything. With any other the payment stays AUTHORIZING and the order can neither be
 * paid again nor expire, until {@link PaymentReconciliation} gets a clear one or somebody looks at it: a guess could
 * charge twice or give away what was paid.
 */
@Component
class PaymentSettlement {

    private static final Logger log = LoggerFactory.getLogger(PaymentSettlement.class);

    /** So long after it was sent, an order to charge the card has arrived or never will. */
    static final Duration NOT_REQUESTED_AFTER = Duration.ofMinutes(10);

    private final PaymentRepository payments;
    private final OrderingApi ordering;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PaymentSettlement(PaymentRepository payments, OrderingApi ordering, TransactionTemplate transaction, Clock clock) {
        this.payments = payments;
        this.ordering = ordering;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** @return whether the payment is settled now, by this call or by an earlier one */
    boolean settle(PaymentRef ref, CaptureResult result) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            ordering.lock(ref.orderId());
            Payment payment = payments.lockById(ref.id()).orElseThrow();
            return payment.getStatus() != PaymentStatus.AUTHORIZING || apply(payment, result);
        }));
    }

    private boolean apply(Payment payment, CaptureResult result) {
        String id = payment.getConversationId();
        return switch (result) {
            case Captured captured -> {
                if (!matches(payment, captured)) {
                    log.error("Payment {}: charged, but not what was asked for; has to be looked at", id);
                    yield false;
                }
                succeed(payment, captured);
                yield true;
            }
            case CaptureResult.Declined declined -> {
                log.info("Payment {}: declined, provider code {}", id, declined.providerErrorCode());
                fail(payment, FailureCode.of(declined.failure()), declined.providerErrorCode());
                yield true;
            }
            case CaptureResult.NotRequested ignored -> {
                if (payment.getAuthorizingAt().plus(NOT_REQUESTED_AFTER).isAfter(clock.instant())) {
                    yield false;
                }
                log.warn("Payment {}: the provider was never told to charge it", id);
                fail(payment, FailureCode.PROVIDER_UNAVAILABLE, null);
                yield true;
            }
            case CaptureResult.Open open -> {
                log.warn("Payment {}: result open, {}", id, open.reason());
                yield false;
            }
            case CaptureResult.Untrusted ignored -> {
                log.error("Payment {}: answer with a wrong signature; has to be looked at", id);
                yield false;
            }
        };
    }

    private static boolean matches(Payment payment, Captured captured) {
        return payment.getProviderPaymentId().equals(captured.providerPaymentId())
                && payment.getConversationId().equals(captured.conversationId())
                && Payment.orderNumber(payment.getConversationId()).equals(captured.basketId())
                && payment.getCurrency().equals(captured.currency())
                && sameAmount(payment.getAmount(), captured.price())
                && sameAmount(payment.getAmount(), captured.paidPrice());
    }

    private static boolean sameAmount(BigDecimal expected, BigDecimal actual) {
        return actual != null && expected.compareTo(actual) == 0;
    }

    private void succeed(Payment payment, Captured captured) {
        Instant now = clock.instant();
        payment.succeed(captured.association(), captured.family(), now);
        Set<UUID> orderItems =
                ordering.paid(payment.getOrderId(), new PaidCard(payment.getCardLast4(), payment.getCardAssociation()));
        Map<String, UUID> known = orderItems.stream().collect(Collectors.toMap(UUID::toString, Function.identity()));
        for (Captured.Item item : captured.items()) {
            UUID orderItem = known.get(item.itemId());
            if (orderItem == null && !PaymentGateway.SHIPPING_ITEM.equals(item.itemId())) {
                // Refunds will need it, but the money is taken: never a reason not to record the payment.
                log.error(
                        "Payment {}: provider transaction {} is for an unknown item",
                        payment.getConversationId(),
                        item.transactionId());
            }
            payment.charged(orderItem, item.transactionId(), item.paidPrice());
        }
    }

    private void fail(Payment payment, FailureCode code, String providerErrorCode) {
        payment.fail(code, providerErrorCode, clock.instant());
        ordering.paymentFailed(payment.getOrderId(), code.shownToCustomer());
    }
}
