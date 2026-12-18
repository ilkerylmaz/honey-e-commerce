package com.kovan.shop.payment.application;

import com.kovan.shop.common.domain.AdminAction;
import com.kovan.shop.payment.domain.Payment;
import com.kovan.shop.payment.domain.Refund;
import com.kovan.shop.payment.domain.RefundStatus;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * An admin worked on a refund, logged with its order (spec F5 §5.5). Never has the reason: it may name people. What
 * happens to the order itself is logged by the ordering module.
 */
record RefundAdminAction(
        UUID actorUserId,
        Action action,
        UUID entityId,
        String entityLabel,
        Map<String, Object> before,
        Map<String, Object> after)
        implements AdminAction {

    enum Action {
        REFUND_STARTED,
        REFUND_FAILED,
        REFUND_RETRIED,
        REFUND_RESOLVED
    }

    /** Named like the ordering module's, so that a search for the order finds both. */
    enum EntityType {
        ORDER
    }

    static RefundAdminAction started(UUID admin, Refund refund) {
        return of(
                admin,
                Action.REFUND_STARTED,
                refund,
                Map.of(),
                Map.of(
                        "refundNo", refund.getRefundNo(),
                        "purpose", refund.getPurpose().name(),
                        "method", refund.getMethod().name(),
                        "amount", refund.getAmount().toPlainString(),
                        "restock", refund.isRestock()));
    }

    static RefundAdminAction retried(UUID admin, Refund refund) {
        return of(admin, Action.REFUND_RETRIED, refund, Map.of(), Map.of("refundNo", refund.getRefundNo()));
    }

    /** An open refund has ended. */
    static RefundAdminAction ended(UUID admin, Action action, Refund refund) {
        Map<String, Object> after = new HashMap<>();
        after.put("refundNo", refund.getRefundNo());
        after.put("refundStatus", refund.getStatus().name());
        if (refund.getFailure() != null) {
            after.put("failureCode", refund.getFailure().name());
        }
        return of(admin, action, refund, Map.of("refundStatus", RefundStatus.PENDING.name()), Map.copyOf(after));
    }

    private static RefundAdminAction of(
            UUID admin, Action action, Refund refund, Map<String, Object> before, Map<String, Object> after) {
        Payment payment = refund.getPayment();
        return new RefundAdminAction(
                admin, action, payment.getOrderId(), Payment.orderNumber(payment.getConversationId()), before, after);
    }

    @Override
    public EntityType entityType() {
        return EntityType.ORDER;
    }
}
