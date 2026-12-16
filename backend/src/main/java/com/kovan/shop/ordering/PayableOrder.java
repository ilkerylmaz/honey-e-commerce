package com.kovan.shop.ordering;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * An unpaid order as a payment provider needs it. The items and the shipping fee add up to {@code grandTotal}.
 *
 * @param shippingFee zero if shipping is free
 */
public record PayableOrder(
        UUID id,
        String number,
        BigDecimal grandTotal,
        String currency,
        BigDecimal shippingFee,
        List<Item> items,
        Buyer buyer,
        Address shippingAddress,
        Address billingAddress) {

    /** A line of the order. */
    public record Item(UUID id, String name, BigDecimal lineTotal) {}

    /**
     * The account that pays.
     *
     * @param firstName may be null, like the last name
     */
    public record Buyer(UUID id, String firstName, String lastName, String email) {

        /** No personal data in logs. */
        @Override
        public String toString() {
            return "Buyer[id=" + id + "]";
        }
    }

    /** @param postalCode may be null */
    public record Address(
            String fullName,
            String phone,
            String cityName,
            String districtName,
            String addressLine,
            String postalCode) {

        /** No personal data in logs. */
        @Override
        public String toString() {
            return "Address[personal data omitted]";
        }
    }
}
