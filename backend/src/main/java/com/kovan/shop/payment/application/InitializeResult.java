package com.kovan.shop.payment.application;

import com.kovan.shop.ordering.PaymentFailure;

/** What became of the first step of a payment. Nothing was charged in any case. */
public sealed interface InitializeResult {

    /** @param threeDsHtml the document that takes the customer to the bank; neither stored nor logged */
    record Prepared(String providerPaymentId, String threeDsHtml) implements InitializeResult {

        @Override
        public String toString() {
            return "Prepared[providerPaymentId=" + providerPaymentId + "]";
        }
    }

    /** The card is not accepted. @param providerErrorCode may be null */
    record Rejected(PaymentFailure failure, String providerErrorCode) implements InitializeResult {}

    /** No usable answer. @param reason for the log: no card data, no text of the provider */
    record Unavailable(String reason) implements InitializeResult {}
}
