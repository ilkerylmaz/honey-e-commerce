package com.kovan.shop.payment.application;

import com.kovan.shop.payment.domain.Refund;

/**
 * A refund with its items loaded.
 *
 * @param createdBy e-mail of the admin; null if the account is deleted
 * @param resolvedBy e-mail of the admin who said how it ended; null if nobody did, or if the account is deleted
 */
public record RefundView(Refund refund, String createdBy, String resolvedBy) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "RefundView[refundNo=" + refund.getRefundNo() + "]";
    }
}
