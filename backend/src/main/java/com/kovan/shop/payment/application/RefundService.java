package com.kovan.shop.payment.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.Permissions;
import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.identity.IdentityApi;
import com.kovan.shop.ordering.OrderingApi;
import com.kovan.shop.ordering.RefundPurpose;
import com.kovan.shop.payment.application.RefundAdminAction.Action;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentStatus;
import com.kovan.shop.payment.domain.Refund;
import com.kovan.shop.payment.domain.RefundCall;
import com.kovan.shop.payment.domain.RefundItem;
import com.kovan.shop.payment.domain.RefundMethod;
import com.kovan.shop.payment.domain.RefundStatus;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import com.kovan.shop.payment.infrastructure.RefundRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gives the money of a paid order back, and with it cancels the order or takes it back (spec F5 §5.3). Every request to
 * the provider is committed before it is sent, and no lock waits for the answer. The order is closed only when all the
 * money surely went back. With an unclear answer the refund stays open and the order stays where it is: nothing here
 * asks again by itself, an admin does.
 *
 * <p>Every change first asks whether the admin may still make it. Locks: order, payment, refund, variants.
 */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final OrderingApi ordering;
    private final IdentityApi identity;
    private final PaymentGateway gateway;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    RefundService(
            PaymentRepository payments,
            RefundRepository refunds,
            OrderingApi ordering,
            IdentityApi identity,
            PaymentGateway gateway,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            Clock clock) {
        this.payments = payments;
        this.refunds = refunds;
        this.ordering = ordering;
        this.identity = identity;
        this.gateway = gateway;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * A committed request to the provider.
     *
     * @param admin who asked for it
     */
    private record Request(
            UUID refundId,
            UUID orderId,
            UUID admin,
            String conversationId,
            String providerPaymentId,
            String currency,
            RefundMethod method,
            RefundCall call) {

        static Request of(Refund refund, UUID admin, RefundCall call) {
            Payment payment = refund.getPayment();
            return new Request(
                    refund.getId(),
                    payment.getOrderId(),
                    admin,
                    refund.getConversationId(),
                    payment.getProviderPaymentId(),
                    payment.getCurrency(),
                    refund.getMethod(),
                    call);
        }
    }

    /**
     * All payments and refunds of an order, whoever's it is.
     *
     * @throws DomainException 404 RESOURCE_NOT_FOUND
     */
    public OrderPaymentsView payments(String number) {
        return transaction.execute(status -> {
            UUID orderId = ordering.orderId(number);
            return new OrderPaymentsView(
                    payments.findByOrderIdOrderByAttemptNo(orderId),
                    refunds.findByOrder(orderId).stream().map(this::view).toList());
        });
    }

    /**
     * Returns when the provider has answered. The answer may be no or unclear: see the status of the refund.
     *
     * @param restock whether the pieces go back into stock; a cancellation always gives them back
     * @throws DomainException 404 RESOURCE_NOT_FOUND, 409 ORDER_INVALID_TRANSITION, REFUND_IN_PROGRESS or
     *     REFUND_PROVIDER_MISMATCH; 401 or 403 if the admin is none any more
     */
    public RefundView start(UUID admin, String number, RefundPurpose purpose, String reason, boolean restock) {
        return run(() -> open(admin, number, purpose, reason, restock));
    }

    /**
     * Asks again for what did not surely go back. Otherwise like {@link #start}.
     *
     * @throws DomainException 404 RESOURCE_NOT_FOUND, 409 REFUND_NOT_OPEN, REFUND_IN_PROGRESS (the last request may
     *     still be under way) or REFUND_PROVIDER_MISMATCH; 401 or 403 if the admin is none any more
     */
    public RefundView retry(UUID admin, String number) {
        return run(() -> reopen(admin, number));
    }

    /**
     * The admin has looked up at the provider how an open refund ended.
     *
     * @param refunded whether all the money went back; otherwise none did
     * @throws DomainException 404 RESOURCE_NOT_FOUND, 409 REFUND_NOT_OPEN, REFUND_IN_PROGRESS or REFUND_PARTLY_DONE;
     *     401 or 403 if the admin is none any more
     */
    public RefundView resolve(UUID admin, String number, boolean refunded) {
        return transaction.execute(status -> {
            Refund refund = lockOpen(admin, number);
            refund.resolve(refunded, admin, clock.instant());
            events.publishEvent(RefundAdminAction.ended(admin, Action.REFUND_RESOLVED, refund));
            log.info("Refund {}: marked {} by admin {}", refund.getConversationId(), refund.getStatus(), admin);
            closeOrder(refund, admin);
            return view(refund);
        });
    }

    private RefundView run(Supplier<Request> opening) {
        Request first = transaction.execute(status -> opening.get());
        Optional<Request> request = Optional.of(first);
        while (request.isPresent()) {
            Request sent = request.get();
            RefundResult result = send(sent);
            request = transaction.execute(status -> settle(sent, result));
        }
        return transaction.execute(
                status -> view(refunds.findById(first.refundId()).orElseThrow()));
    }

    private Request open(UUID admin, String number, RefundPurpose purpose, String reason, boolean restock) {
        identity.requirePermission(admin, Permissions.ORDER_MANAGE);
        UUID orderId = ordering.orderId(number);
        ordering.startRefund(orderId, purpose);
        Payment payment = payments.lockByOrder(orderId, Set.of(PaymentStatus.SUCCEEDED)).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Order " + orderId + " is paid without a payment"));
        requireProvider(payment);
        Instant now = clock.instant();
        Refund refund = refunds.save(
                new Refund(payment, refunds.lastRefundNo(payment.getId()) + 1, purpose, restock, reason, admin, now));
        events.publishEvent(RefundAdminAction.started(admin, refund));
        log.info("Refund {}: {} started by admin {}", refund.getConversationId(), refund.getMethod(), admin);
        return Request.of(refund, admin, refund.nextCall(now));
    }

    private Request reopen(UUID admin, String number) {
        Refund refund = lockOpen(admin, number);
        requireProvider(refund.getPayment());
        events.publishEvent(RefundAdminAction.retried(admin, refund));
        log.info("Refund {}: tried again by admin {}", refund.getConversationId(), admin);
        return Request.of(refund, admin, refund.retry(clock.instant()));
    }

    /** The order's open refund, if nobody is waiting for the provider's answer right now. */
    private Refund lockOpen(UUID admin, String number) {
        identity.requirePermission(admin, Permissions.ORDER_MANAGE);
        UUID orderId = ordering.orderId(number);
        ordering.lockForRefund(orderId);
        Refund refund = refunds.lockOpen(orderId).orElseThrow(() -> conflict(ErrorCodes.REFUND_NOT_OPEN));
        if (refund.isBusy(clock.instant())) {
            throw conflict(ErrorCodes.REFUND_IN_PROGRESS);
        }
        return refund;
    }

    /** Only the provider that took the money can give it back. */
    private void requireProvider(Payment payment) {
        if (payment.getProvider() != gateway.provider()) {
            throw conflict(ErrorCodes.REFUND_PROVIDER_MISMATCH);
        }
    }

    private RefundResult send(Request request) {
        RefundCall call = request.call();
        try {
            return switch (request.method()) {
                case CANCEL ->
                    gateway.cancel(new PaymentGateway.CancelCommand(
                            request.conversationId(), request.providerPaymentId(), call.amount(), request.currency()));
                case REFUND ->
                    gateway.refund(new PaymentGateway.RefundCommand(
                            request.conversationId(),
                            request.providerPaymentId(),
                            call.providerTransactionId(),
                            call.amount(),
                            request.currency()));
            };
        } catch (RuntimeException ex) {
            // The money may have gone back.
            log.error("Refund {}: failed unexpectedly", request.conversationId(), ex);
            return new RefundResult.Unclear(ex.getClass().getName(), null);
        }
    }

    /** Records the answer. @return the request for the next item, if there is one to send */
    private Optional<Request> settle(Request request, RefundResult result) {
        ordering.lockForRefund(request.orderId());
        Refund refund = refunds.lockById(request.refundId()).orElseThrow();
        if (refund.getStatus() != RefundStatus.PENDING) {
            // An admin has said meanwhile how it ended.
            log.error(
                    "Refund {}: late answer {}, but it is already {}; has to be looked at",
                    request.conversationId(),
                    result,
                    refund.getStatus());
            return Optional.empty();
        }
        record(refund, request, result);
        if (refund.getStatus() == RefundStatus.PENDING) {
            return result instanceof RefundResult.Refunded && refund.isLatest(request.call())
                    ? Optional.of(Request.of(refund, request.admin(), refund.nextCall(clock.instant())))
                    : Optional.empty();
        }
        if (refund.getStatus() == RefundStatus.FAILED) {
            events.publishEvent(RefundAdminAction.ended(request.admin(), Action.REFUND_FAILED, refund));
        }
        closeOrder(refund, request.admin());
        return Optional.empty();
    }

    private void record(Refund refund, Request request, RefundResult result) {
        String id = request.conversationId();
        RefundCall call = request.call();
        switch (result) {
            case RefundResult.Refunded refunded -> refund.succeeded(call, refunded.reference(), clock.instant());
            case RefundResult.Refused refused -> {
                log.warn("Refund {}: refused, provider code {}", id, refused.providerErrorCode());
                refund.refused(call, refused.failure(), refused.providerErrorCode(), clock.instant());
            }
            case RefundResult.Unclear unclear -> {
                log.warn("Refund {}: result unclear, {}", id, unclear.reason());
                refund.unclear(call, unclear.providerErrorCode());
            }
            case RefundResult.Untrusted ignored -> {
                log.error("Refund {}: the answer can not be trusted; has to be looked at", id);
                refund.unclear(call, null);
            }
        }
    }

    /** What the end of the refund means for the order. */
    private void closeOrder(Refund refund, UUID admin) {
        UUID orderId = refund.getPayment().getOrderId();
        if (refund.getStatus() == RefundStatus.SUCCEEDED) {
            ordering.refunded(orderId, admin, refund.isRestock());
        } else {
            ordering.refundFailed(orderId);
        }
    }

    private RefundView view(Refund refund) {
        // Loads the items and what was charged for them while there is a transaction.
        refund.getItems().forEach(RefundItem::getOrderItemId);
        return new RefundView(refund, email(refund.getCreatedBy()), email(refund.getResolvedBy()));
    }

    /** @param admin may be null */
    private String email(UUID admin) {
        return Optional.ofNullable(admin)
                .flatMap(identity::findCustomer)
                .map(CustomerAccount::email)
                .orElse(null);
    }

    private static DomainException conflict(String code) {
        return new DomainException(code, HttpStatus.CONFLICT);
    }
}
