package com.kovan.shop.notification;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the mail about a paid order shows.
 *
 * @param shippingFee zero if shipping is free
 * @param taxTotal the VAT inside {@code grandTotal}
 * @param link the order's page in the shop
 */
public record OrderConfirmation(
        String orderNumber,
        List<Line> lines,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal grandTotal,
        BigDecimal taxTotal,
        Address shippingAddress,
        String link) {

    /**
     * @param weightGrams may be null, like the volume and the packaging
     * @param packaging the name of the catalog's packaging; its text is {@code mail.packaging.<name>}
     */
    public record Line(
            String productName,
            Integer weightGrams,
            Integer volumeMl,
            String packaging,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {}

    /** @param postalCode may be null */
    public record Address(
            String fullName, String addressLine, String districtName, String cityName, String postalCode) {

        /** No personal data in logs. */
        @Override
        public String toString() {
            return "Address[personal data omitted]";
        }
    }
}
