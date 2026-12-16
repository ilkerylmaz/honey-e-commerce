package com.kovan.shop.payment.application;

/**
 * What the customer's browser brings back from the bank, exactly as received: any part may be null, and none of it is
 * true before {@link PaymentGateway#verifyCallback} says so.
 *
 * @param providerPaymentId only set after a successful 3D Secure step; iyzico sends an empty one otherwise, which is
 *     null here
 */
public record ThreeDsCallback(
        String status,
        String providerPaymentId,
        String conversationData,
        String conversationId,
        String mdStatus,
        String signature) {

    public ThreeDsCallback {
        providerPaymentId = providerPaymentId == null || providerPaymentId.isEmpty() ? null : providerPaymentId;
    }

    /** The bank has recognised the customer. */
    public boolean succeeded() {
        return "success".equals(status) && "1".equals(mdStatus);
    }

    @Override
    public String toString() {
        return "ThreeDsCallback[omitted]";
    }
}
