package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.payment.application.CaptureResult;
import com.kovan.shop.payment.application.InitializeResult;
import com.kovan.shop.payment.application.PaymentGateway;
import com.kovan.shop.payment.application.ThreeDsCallback;
import com.kovan.shop.payment.domain.PaymentProvider;

/**
 * Stands in for the iyzico adapter, which comes with phase 4.3b, so that dev and prod start: refuses every payment (502
 * PAYMENT_PROVIDER_UNAVAILABLE) and calls nobody.
 */
final class IyzicoPaymentGateway implements PaymentGateway {

    private static final String NOT_CONNECTED = "iyzico is not connected yet";

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.IYZICO;
    }

    @Override
    public InitializeResult initialize(InitializeCommand command) {
        return new InitializeResult.Unavailable(NOT_CONNECTED);
    }

    @Override
    public boolean verifyCallback(ThreeDsCallback callback) {
        return false;
    }

    @Override
    public CaptureResult authorize(ThreeDsCallback callback) {
        return new CaptureResult.Open(NOT_CONNECTED);
    }

    @Override
    public CaptureResult retrieve(String conversationId, String providerPaymentId) {
        return new CaptureResult.Open(NOT_CONNECTED);
    }
}
