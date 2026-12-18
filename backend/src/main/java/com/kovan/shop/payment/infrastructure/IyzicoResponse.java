package com.kovan.shop.payment.infrastructure;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What is read of iyzico's answers; every part may be null. Its error message is left out on purpose: nobody may log it
 * (spec F4 §8.2).
 *
 * @param threeDSHtmlContent base64
 * @param paymentStatus only of /payment/detail
 * @param paymentTransactionId only of a refund, like {@code refundHostReference}
 * @param cancelHostReference only of a cancellation
 */
record IyzicoResponse(
        String status,
        String errorCode,
        String conversationId,
        String paymentId,
        String threeDSHtmlContent,
        BigDecimal price,
        BigDecimal paidPrice,
        String currency,
        String basketId,
        Integer fraudStatus,
        String paymentStatus,
        String cardAssociation,
        String cardFamily,
        List<ItemTransaction> itemTransactions,
        String paymentTransactionId,
        String refundHostReference,
        String cancelHostReference,
        String signature) {

    /** Fits payments.provider_error_code and is safe in a log. */
    private static final Pattern ERROR_CODE = Pattern.compile("[0-9A-Za-z_-]{1,20}");

    record ItemTransaction(String itemId, String paymentTransactionId, BigDecimal paidPrice) {}

    boolean succeeded() {
        return "success".equals(status);
    }

    @Override
    public String errorCode() {
        return errorCode != null && ERROR_CODE.matcher(errorCode).matches() ? errorCode : null;
    }

    boolean isInitializeSignedWith(String secretKey) {
        return HmacSha256.matches(HmacSha256.ofFields(secretKey, paymentId, conversationId), signature);
    }

    /** Of the answers to charging a card and to asking for a payment. */
    boolean isPaymentSignedWith(String secretKey) {
        return HmacSha256.matches(
                HmacSha256.ofFields(
                        secretKey,
                        paymentId,
                        currency,
                        basketId,
                        conversationId,
                        signedAmount(paidPrice),
                        signedAmount(price)),
                signature);
    }

    boolean isRefundSignedWith(String secretKey) {
        return HmacSha256.matches(
                HmacSha256.ofFields(secretKey, paymentId, signedAmount(price), currency, conversationId), signature);
    }

    /** iyzico signs amounts without trailing zeros: 50.00 as 50, 10.50 as 10.5. */
    private static String signedAmount(BigDecimal amount) {
        return amount == null ? null : amount.stripTrailingZeros().toPlainString();
    }

    @Override
    public String toString() {
        return "IyzicoResponse[status=" + status + ", errorCode=" + errorCode() + ", paymentStatus=" + paymentStatus
                + "]";
    }
}
