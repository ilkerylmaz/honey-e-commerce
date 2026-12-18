package com.kovan.shop.payment.application;

import com.kovan.shop.ordering.PayableOrder;
import com.kovan.shop.payment.domain.CardDetails;
import com.kovan.shop.payment.domain.PaymentProvider;
import java.math.BigDecimal;

/**
 * The payment provider (ADR-0004, spec F4 §8.1). A payment takes three steps: {@link #initialize} prepares the 3D Secure
 * page, the customer's browser brings the bank's answer to {@link #CALLBACK_PATH}, {@link #authorize} charges the card.
 * Nothing is charged before the last one. Never call it within a transaction.
 *
 * <p>The methods answer instead of throwing: what a failure means for the money differs from step to step. Nothing an
 * adapter logs or returns contains card data or a message of the provider.
 */
public interface PaymentGateway {

    /** Where the bank's page sends the customer's browser back to (POST). */
    String CALLBACK_PATH = "/api/v1/payments/iyzico/callback";

    /** The basket item id of the shipping fee; every other basket item has the id of its order item. */
    String SHIPPING_ITEM = "SHIPPING";

    PaymentProvider provider();

    /** Charges nothing. */
    InitializeResult initialize(InitializeCommand command);

    /** Whether the callback really comes from the provider. */
    boolean verifyCallback(ThreeDsCallback callback);

    /** Charges the card. Called at most once for a payment. */
    CaptureResult authorize(AuthorizeCommand command);

    /** Asks for the result of a payment that {@link #authorize} left open. Charges nothing. */
    CaptureResult retrieve(String conversationId, String providerPaymentId);

    /** Gives a whole payment back. Banks only do that on the day of the payment (spec F5 §5.3). */
    RefundResult cancel(CancelCommand command);

    /** Gives back what was charged for one item of a payment. */
    RefundResult refund(RefundCommand command);

    /**
     * @param conversationId identifies the payment in every later step
     * @param order its number is the basket id, its total the price
     * @param clientIp of the customer
     */
    record InitializeCommand(String conversationId, PayableOrder order, CardDetails card, String clientIp) {}

    /**
     * What to charge comes from our payment, never from the callback.
     *
     * @param conversationData of the callback, handed back to the provider as it is; may be null
     */
    record AuthorizeCommand(
            String conversationId,
            String providerPaymentId,
            String conversationData,
            String orderNumber,
            BigDecimal amount,
            String currency) {}

    /**
     * @param conversationId identifies the refund, not the payment
     * @param amount of the whole payment; the provider is not told, but has to say the same
     */
    record CancelCommand(String conversationId, String providerPaymentId, BigDecimal amount, String currency) {}

    /**
     * @param conversationId identifies the refund, the same one for all its items
     * @param providerPaymentId the provider is not told, but has to say the same
     * @param providerTransactionId what was charged for the item
     * @param amount all that was charged for the item
     */
    record RefundCommand(
            String conversationId,
            String providerPaymentId,
            String providerTransactionId,
            BigDecimal amount,
            String currency) {}
}
