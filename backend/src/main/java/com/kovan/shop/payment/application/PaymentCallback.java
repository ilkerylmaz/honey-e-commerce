package com.kovan.shop.payment.application;

import com.kovan.shop.ordering.OrderingApi;
import com.kovan.shop.payment.domain.FailureCode;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentStatus;
import com.kovan.shop.payment.infrastructure.PaymentRef;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The customer is back from the bank (spec F4 §5.4). Anyone can send a callback, so nothing happens before its
 * signature is checked. Then the attempt is committed as AUTHORIZING and only after that the card is charged: whoever
 * commits that step is the only one to charge, and a crash leaves a trace for {@link PaymentReconciliation}.
 */
@Service
public class PaymentCallback {

    private static final Logger log = LoggerFactory.getLogger(PaymentCallback.class);

    /** Anything else is none of ours and does not need the database to say so. */
    private static final Pattern CONVERSATION_ID = Pattern.compile("[A-Z0-9-]{1,40}");

    private final PaymentRepository payments;
    private final OrderingApi ordering;
    private final PaymentGateway gateway;
    private final PaymentSettlement settlement;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PaymentCallback(
            PaymentRepository payments,
            OrderingApi ordering,
            PaymentGateway gateway,
            PaymentSettlement settlement,
            TransactionTemplate transaction,
            Clock clock) {
        this.payments = payments;
        this.ordering = ordering;
        this.gateway = gateway;
        this.settlement = settlement;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Never throws: the customer is sent to the result page whatever happens, and reads there how the order stands.
     *
     * @return the number of the order the callback is about; empty if there is no such payment
     */
    public Optional<String> handle(ThreeDsCallback callback) {
        Optional<PaymentRef> found = Optional.empty();
        try {
            found = callback.conversationId() != null
                            && CONVERSATION_ID
                                    .matcher(callback.conversationId())
                                    .matches()
                    ? payments.findRef(callback.conversationId())
                    : Optional.empty();
            found.ifPresentOrElse(
                    payment -> process(payment, callback), () -> log.warn("Payment callback without a known payment"));
        } catch (RuntimeException ex) {
            log.error(
                    "Payment callback failed, payment {}",
                    found.map(PaymentRef::conversationId).orElse("unknown"),
                    ex);
        }
        return found.map(PaymentRef::orderNumber);
    }

    private void process(PaymentRef payment, ThreeDsCallback callback) {
        if (payment.provider() != gateway.provider() || !gateway.verifyCallback(callback)) {
            log.warn("Payment {}: callback with a wrong signature ignored", payment.conversationId());
            return;
        }
        if (callback.providerPaymentId() == null
                ? callback.succeeded()
                : !callback.providerPaymentId().equals(payment.providerPaymentId())) {
            log.warn("Payment {}: callback for another provider payment ignored", payment.conversationId());
            return;
        }
        if (!Boolean.TRUE.equals(transaction.execute(status -> mayCharge(payment, callback.succeeded())))) {
            return;
        }
        settlement.settle(payment, authorize(payment, callback));
    }

    /** @return true if the caller has to charge the card now; nobody else gets a true for the same payment */
    private boolean mayCharge(PaymentRef ref, boolean recognised) {
        ordering.lock(ref.orderId());
        Payment payment = payments.lockById(ref.id()).orElseThrow();
        Instant now = clock.instant();
        if (payment.getStatus() != PaymentStatus.THREEDS_PENDING) {
            log.info("Payment {}: callback ignored, it is {}", ref.conversationId(), payment.getStatus());
            return false;
        }
        if (!recognised) {
            payment.fail(FailureCode.THREEDS_FAILED, null, now);
            ordering.paymentFailed(ref.orderId(), FailureCode.THREEDS_FAILED.shownToCustomer());
            log.info("Payment {}: 3D Secure failed", ref.conversationId());
            return false;
        }
        if (!ordering.startCapture(ref.orderId())) {
            payment.fail(FailureCode.ORDER_EXPIRED, null, now);
            log.info("Payment {}: order not payable any more, nothing charged", ref.conversationId());
            return false;
        }
        payment.authorize(now);
        return true;
    }

    private CaptureResult authorize(PaymentRef payment, ThreeDsCallback callback) {
        try {
            return gateway.authorize(new PaymentGateway.AuthorizeCommand(
                    payment.conversationId(),
                    payment.providerPaymentId(),
                    callback.conversationData(),
                    payment.orderNumber(),
                    payment.amount(),
                    payment.currency()));
        } catch (RuntimeException ex) {
            // The card may have been charged.
            log.error("Payment {}: charging failed unexpectedly", payment.conversationId(), ex);
            return new CaptureResult.Open(ex.getClass().getName());
        }
    }
}
