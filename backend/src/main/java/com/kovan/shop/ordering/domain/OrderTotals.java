package com.kovan.shop.ordering.domain;

import com.kovan.shop.cart.PurchasableLine;
import java.math.BigDecimal;
import java.util.List;

/**
 * What an order costs (spec F4 §5.2).
 *
 * @param subtotal sum of the lines
 * @param shippingTaxRate VAT of the shipping fee in percent
 * @param taxTotal the VAT of every line, each rounded on its own, and of the shipping fee
 */
public record OrderTotals(
        BigDecimal subtotal, BigDecimal shippingFee, int shippingTaxRate, BigDecimal taxTotal, BigDecimal grandTotal) {

    public static OrderTotals of(List<PurchasableLine> lines, BigDecimal shippingFee, int shippingTaxRate) {
        BigDecimal subtotal = subtotal(lines);
        BigDecimal taxTotal = lines.stream()
                .map(line -> Vat.includedIn(line.lineTotal(), line.variant().taxRate()))
                .reduce(Vat.includedIn(shippingFee, shippingTaxRate), BigDecimal::add);
        return new OrderTotals(subtotal, shippingFee, shippingTaxRate, taxTotal, subtotal.add(shippingFee));
    }

    public static BigDecimal subtotal(List<PurchasableLine> lines) {
        return lines.stream().map(PurchasableLine::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
