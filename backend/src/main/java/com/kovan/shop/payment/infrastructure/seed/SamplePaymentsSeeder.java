package com.kovan.shop.payment.infrastructure.seed;

import com.kovan.shop.common.infrastructure.seed.SampleData;
import com.kovan.shop.ordering.RefundPurpose;
import com.kovan.shop.ordering.SampleOrdersCreated;
import com.kovan.shop.ordering.SampleOrdersCreated.PaidOrder;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.PaymentProvider;
import com.kovan.shop.payment.domain.Refund;
import com.kovan.shop.payment.domain.RefundStatus;
import com.kovan.shop.payment.infrastructure.PaymentRepository;
import com.kovan.shop.payment.infrastructure.RefundRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The payments of the sample orders, and the refunds of those that were cancelled or returned (spec F6 §9). They belong
 * to the simulated provider, whatever provider the application runs with: no real one has ever heard of them.
 */
@SampleData
class SamplePaymentsSeeder {

    private static final Duration THREE_DS = Duration.ofMinutes(1);

    private final PaymentRepository payments;
    private final RefundRepository refunds;

    SamplePaymentsSeeder(PaymentRepository payments, RefundRepository refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(SampleOrdersCreated orders) {
        for (PaidOrder order : orders.paid()) {
            Payment payment = payments.save(payment(order));
            if (order.refund() != null) {
                refund(payment, order.refund(), orders.adminId());
            }
        }
        payments.flush();
    }

    private static Payment payment(PaidOrder order) {
        String reference = "sample-" + order.number();
        Instant startedAt = order.paidAt().minus(THREE_DS);
        Payment payment = new Payment(
                order.id(),
                order.number(),
                1,
                PaymentProvider.MOCK,
                order.grandTotal(),
                order.currency(),
                UUID.randomUUID(),
                order.card().last4(),
                startedAt);
        payment.awaitThreeDs(reference, startedAt);
        payment.authorize(order.paidAt());
        payment.succeed(order.card().association(), null, order.paidAt());
        int part = 1;
        for (SampleOrdersCreated.Item item : order.items()) {
            payment.charged(item.id(), reference + "-" + part++, item.lineTotal());
        }
        if (order.shippingFee().signum() > 0) {
            payment.charged(null, reference + "-" + part, order.shippingFee());
        }
        return payment;
    }

    private void refund(Payment payment, SampleOrdersCreated.Refund sample, UUID admin) {
        Instant at = sample.refundedAt();
        String reason = sample.purpose() == RefundPurpose.RETURN
                ? "Müşteri paketi açmadan iade etti"
                : "Müşteri vazgeçtiğini bildirdi";
        // Saved first: a request to the provider names the refund's item by its id.
        Refund refund = refunds.save(new Refund(payment, 1, sample.purpose(), true, reason, admin, at));
        while (refund.getStatus() == RefundStatus.PENDING) {
            refund.succeeded(refund.nextCall(at), "sample-" + refund.getConversationId(), at);
        }
    }
}
