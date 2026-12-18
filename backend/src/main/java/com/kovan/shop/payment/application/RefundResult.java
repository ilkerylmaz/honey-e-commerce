package com.kovan.shop.payment.application;

import com.kovan.shop.payment.domain.RefundFailure;

/** What the provider says about giving money back (spec F5 §5.3). */
public sealed interface RefundResult {

    /** The money went back, all that was asked for. @param reference the provider's; may be null */
    record Refunded(String reference) implements RefundResult {}

    /** Refused. If an earlier request for the same money was left unclear, the success of that one may be the reason. */
    record Refused(RefundFailure failure, String providerErrorCode) implements RefundResult {}

    /**
     * Nobody knows: no or no usable answer.
     *
     * @param reason for the log: no text of the provider
     * @param providerErrorCode may be null
     */
    record Unclear(String reason, String providerErrorCode) implements RefundResult {}

    /** Says success, but without the right signature or not about what was asked for. */
    record Untrusted() implements RefundResult {}
}
