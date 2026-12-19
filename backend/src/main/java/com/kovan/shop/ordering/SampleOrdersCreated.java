package com.kovan.shop.ordering;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The sample orders of a developer's database were created (spec F6 §9), and these of them are paid. Published inside the
 * creating transaction, so that no paid order is ever without its payment. Never published outside the local profile.
 */
public record SampleOrdersCreated(UUID adminId, List<PaidOrder> paid) {

    /**
     * The items and the shipping fee add up to {@code grandTotal}.
     *
     * @param refund null unless the money went back
     */
    public record PaidOrder(
            UUID id,
            String number,
            BigDecimal grandTotal,
            String currency,
            BigDecimal shippingFee,
            List<Item> items,
            PaidCard card,
            Instant paidAt,
            Refund refund) {}

    public record Item(UUID id, BigDecimal lineTotal) {}

    public record Refund(RefundPurpose purpose, Instant refundedAt) {}
}
