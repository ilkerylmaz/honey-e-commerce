package com.kovan.shop.cart.application;

import com.kovan.shop.cart.ShippingQuote;
import com.kovan.shop.cart.domain.CartContents;
import java.math.BigDecimal;

/** A cart as it is now: lines, notices and what it costs with shipping. */
public record CartView(CartContents contents, ShippingQuote shipping) {

    public BigDecimal total() {
        return contents.subtotal().add(shipping.fee());
    }
}
