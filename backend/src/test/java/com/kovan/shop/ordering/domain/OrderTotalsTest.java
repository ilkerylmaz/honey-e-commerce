package com.kovan.shop.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Spec F4 §5.2. */
class OrderTotalsTest {

    @Test
    void addsUpLinesShippingAndTheirVat() {
        OrderTotals totals = OrderTotals.of(
                List.of(line("101.00", 2, 1), line("55.00", 1, 10), line("12.00", 5, 20)), new BigDecimal("49.00"), 20);

        assertThat(totals.subtotal()).isEqualByComparingTo("317.00");
        assertThat(totals.shippingFee()).isEqualByComparingTo("49.00");
        assertThat(totals.grandTotal()).isEqualByComparingTo("366.00");
        // 2.00 + 5.00 + 10.00 + 8.17
        assertThat(totals.taxTotal()).isEqualByComparingTo("25.17");
    }

    /** The total is the sum of the amounts stored with the lines, not the VAT of the sum. */
    @Test
    void roundsTheVatOfEachLineOnItsOwn() {
        OrderTotals totals =
                OrderTotals.of(List.of(line("0.03", 1, 20), line("0.03", 1, 20)), new BigDecimal("0.00"), 20);

        // 0.005 each; the VAT of 0.06 would be 0.01.
        assertThat(totals.taxTotal()).isEqualByComparingTo("0.02");
    }

    static PurchasableLine line(String price, int quantity, int taxRate) {
        BigDecimal unitPrice = new BigDecimal(price);
        VariantSnapshot variant = new VariantSnapshot(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SKU",
                ProductType.HONEY,
                "bal",
                "Bal",
                null,
                250,
                null,
                null,
                null,
                unitPrice,
                taxRate,
                100,
                5,
                StockStatus.IN_STOCK,
                true);
        return new PurchasableLine(variant, quantity, unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }
}
