package com.kovan.shop.cart;

import java.math.BigDecimal;

/** The one place that computes the shipping fee, for the cart summary and for checkout (ADR-0010, spec F3 §8). */
public interface ShippingApi {

    /** @param subtotal sum of the lines that can be bought, VAT included */
    ShippingQuote quote(BigDecimal subtotal);
}
