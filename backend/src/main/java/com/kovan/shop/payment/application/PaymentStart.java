package com.kovan.shop.payment.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.ordering.OrderingApi;
import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.payment.domain.FailureCode;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentStatus;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Starts an attempt to pay an order (spec F4 §5.4). The provider is asked between two transactions, so no lock waits for
 * it. Nothing is charged here: an attempt that gets stuck anywhere on the way does no harm, the next one replaces it.
 */
@Service
public class PaymentStart {

    private static final Logger log = LoggerFactory.getLogger(PaymentStart.class);

    private final PaymentRepository payments;
    private final OrderingApi ordering;
    private final PaymentGateway gateway;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PaymentStart(
            PaymentRepository payments,
            OrderingApi ordering,
            PaymentGateway gateway,
            TransactionTemplate transaction,
            Clock clock) {
        this.payments = payments;
        this.ordering = ordering;
        this.gateway = gateway;
        this.transaction = transaction;
        this.clock = clock;
    }

    private record Attempt(UUID paymentId, String conversationId, PayableOrder order) {}

    /**
     * @return the document that takes the customer to the bank's 3D Secure page
     * @throws DomainException 404 for an order that is not the customer's, 409 ORDER_NOT_PAYABLE, PAYMENT_IN_PROGRESS
     *     or PAYMENT_ALREADY_STARTED, 422 PAYMENT_CARD_REJECTED, 502 PAYMENT_PROVIDER_UNAVAILABLE
     */
    public String start(StartPaymentCommand command) {
        Attempt attempt = transaction.execute(status -> open(command));
        return switch (initialize(attempt, command)) {
            case InitializeResult.Prepared prepared -> {
                if (!Boolean.TRUE.equals(transaction.execute(status -> prepared(attempt, prepared)))) {
                    // Another attempt has replaced this one while the provider was answering.
                    throw new DomainException(ErrorCodes.PAYMENT_ALREADY_STARTED, HttpStatus.CONFLICT);
                }
                yield prepared.threeDsHtml();
            }
            case InitializeResult.Rejected rejected -> {
                log.info(
                        "Payment {}: card rejected, provider code {}",
                        attempt.conversationId(),
                        rejected.providerErrorCode());
                fail(attempt, FailureCode.of(rejected.failure()), rejected.providerErrorCode());
                throw new DomainException(ErrorCodes.PAYMENT_CARD_REJECTED, HttpStatus.UNPROCESSABLE_CONTENT);
            }
            case InitializeResult.Unavailable unavailable -> {
                log.warn("Payment {}: provider unavailable, {}", attempt.conversationId(), unavailable.reason());
                fail(attempt, FailureCode.PROVIDER_UNAVAILABLE, null);
                throw new DomainException(ErrorCodes.PAYMENT_PROVIDER_UNAVAILABLE, HttpStatus.BAD_GATEWAY);
            }
        };
    }

    private Attempt open(StartPaymentCommand command) {
        PayableOrder order = ordering.beginPayment(command.userId(), command.orderNumber());
        if (payments.existsByOrderIdAndIdempotencyKey(order.id(), command.idempotencyKey())) {
            throw new DomainException(ErrorCodes.PAYMENT_ALREADY_STARTED, HttpStatus.CONFLICT);
        }
        Instant now = clock.instant();
        payments.lockByOrder(order.id(), PaymentStatus.REPLACEABLE)
                .forEach(earlier -> earlier.fail(FailureCode.SUPERSEDED, null, now));
        Payment payment = payments.save(new Payment(
                order.id(),
                order.number(),
                payments.lastAttemptNo(order.id()) + 1,
                gateway.provider(),
                order.grandTotal(),
                order.currency(),
                command.idempotencyKey(),
                command.card().last4(),
                now));
        return new Attempt(payment.getId(), payment.getConversationId(), order);
    }

    private InitializeResult initialize(Attempt attempt, StartPaymentCommand command) {
        try {
            return gateway.initialize(new PaymentGateway.InitializeCommand(
                    attempt.conversationId(), attempt.order(), command.card(), command.clientIp()));
        } catch (RuntimeException ex) {
            // Only the type: a message could quote the request, and that has the card.
            return new InitializeResult.Unavailable(ex.getClass().getName());
        }
    }

    /**
     * The order is not touched, so its lock is not needed: the one of the attempt is enough to see a replacement.
     *
     * @return false if the attempt was replaced meanwhile
     */
    private boolean prepared(Attempt attempt, InitializeResult.Prepared prepared) {
        Payment payment = payments.lockById(attempt.paymentId()).orElseThrow();
        if (payment.getStatus() != PaymentStatus.INITIATED) {
            return false;
        }
        payment.awaitThreeDs(prepared.providerPaymentId(), clock.instant());
        return true;
    }

    /** Leaves everything alone if the attempt was replaced meanwhile: the order is about the newer one then. */
    private void fail(Attempt attempt, FailureCode code, String providerErrorCode) {
        transaction.executeWithoutResult(status -> {
            ordering.lock(attempt.order().id());
            Payment payment = payments.lockById(attempt.paymentId()).orElseThrow();
            if (payment.getStatus() == PaymentStatus.INITIATED) {
                payment.fail(code, providerErrorCode, clock.instant());
                ordering.paymentFailed(attempt.order().id(), code.shownToCustomer());
            }
        });
    }
}
