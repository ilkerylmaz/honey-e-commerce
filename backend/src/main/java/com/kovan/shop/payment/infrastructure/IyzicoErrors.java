package com.kovan.shop.payment.infrastructure;

import com.kovan.shop.ordering.PaymentFailure;
import com.kovan.shop.payment.domain.RefundFailure;
import java.util.Optional;
import java.util.Set;

/** iyzico's error codes (spec F4 §7.2, https://docs.iyzico.com/en/add-ons/error-codes). */
final class IyzicoErrors {

    /**
     * The bank did not answer, or not clearly: unknown error (10202), unreadable answer (10204), system errors (10214,
     * 10241, 10242), timeouts (10219, 10240). The card may have been charged.
     */
    private static final Set<String> UNCLEAR = Set.of("10202", "10204", "10214", "10219", "10240", "10241", "10242");

    /**
     * Of a refund (spec F5 §5.3): also a system error of iyzico (1, 2), and more refunded than was paid (10245), which
     * could mean that the money went back before.
     */
    private static final Set<String> UNCLEAR_FOR_REFUND = Set.of("1", "2", "10245");

    private IyzicoErrors() {}

    /** Empty if the money may have gone back. Any other code, whatever the reason, says that it did not. */
    static Optional<RefundFailure> refundRefusal(String code) {
        if (code == null || UNCLEAR.contains(code) || UNCLEAR_FOR_REFUND.contains(code)) {
            return Optional.empty();
        }
        return Optional.of(
                switch (code) {
                    // The bank has not closed the day of the payment yet.
                    case "10223" -> RefundFailure.TRY_TOMORROW;
                    case "10237" -> RefundFailure.NOT_REFUNDABLE;
                    default -> RefundFailure.REFUSED;
                });
    }

    /** Empty unless the code says that the card was surely not charged and that the card is the reason. */
    static Optional<PaymentFailure> refusal(String code) {
        if (code == null || UNCLEAR.contains(code)) {
            return Optional.empty();
        }
        return switch (code) {
            // Not enough money, or over the limit of the card.
            case "10051", "10224", "10248" -> Optional.of(PaymentFailure.INSUFFICIENT_FUNDS);
            // 13 and 14: iyzico itself refuses the expiry date.
            case "10054", "10229", "13", "14" -> Optional.of(PaymentFailure.CARD_EXPIRED);
            case "10084", "15" -> Optional.of(PaymentFailure.CVC_INVALID);
            // Closed for this kind of payment: online (10093), by the card (10201, 10225), foreign cards (10221).
            case "10057", "10058", "10093", "10201", "10221", "10225" -> Optional.of(PaymentFailure.CARD_NOT_PERMITTED);
            // 12: invalid card number. 6001: iyzico's fraud check.
            case "12", "6001" -> Optional.of(PaymentFailure.CARD_DECLINED);
            // The bank does not even start 3D Secure for the card.
            case "5099" -> Optional.of(PaymentFailure.THREEDS_FAILED);
            // Any other answer of a bank. Lost, stolen or suspected of fraud: the customer is not told.
            default -> code.matches("10\\d{3}") ? Optional.of(PaymentFailure.CARD_DECLINED) : Optional.empty();
        };
    }
}
