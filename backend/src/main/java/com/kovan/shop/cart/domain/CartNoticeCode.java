package com.kovan.shop.cart.domain;

/** What the customer should know about the cart (spec F3 §3, §5). Not errors. */
public enum CartNoticeCode {
    /** The quantity was cut to the stock or to the limit per line. */
    QUANTITY_REDUCED,
    /** The line stays but does not count; reported as long as it lasts. */
    OUT_OF_STOCK,
    /** The line was removed: the product is not on sale any more. */
    UNAVAILABLE,
    /** A guest line was dropped while merging: the cart is full. */
    LINE_LIMIT
}
