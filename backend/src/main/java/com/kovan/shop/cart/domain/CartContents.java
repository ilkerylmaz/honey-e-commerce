package com.kovan.shop.cart.domain;

import java.math.BigDecimal;
import java.util.List;

/** A corrected and priced cart: what {@link CartCalculator} makes of the remembered lines. */
public record CartContents(List<PricedLine> lines, List<CartNotice> notices) {

    public CartContents {
        lines = List.copyOf(lines);
        notices = List.copyOf(notices);
    }

    /** Pieces that can be bought: lines out of stock do not count. */
    public int itemCount() {
        return lines.stream()
                .filter(PricedLine::inStock)
                .mapToInt(PricedLine::quantity)
                .sum();
    }

    public BigDecimal subtotal() {
        return lines.stream().map(PricedLine::lineTotal).reduce(Money.ZERO, BigDecimal::add);
    }
}
