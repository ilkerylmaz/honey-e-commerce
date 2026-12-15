package com.kovan.shop.cart;

import java.math.BigDecimal;

/**
 * What shipping costs for a subtotal (spec F3 §5.1 rule 4).
 *
 * @param fee 0 for an empty cart and from the threshold on
 * @param freeThreshold the subtotal from which shipping is free
 * @param remaining what is missing to the threshold, never negative
 */
public record ShippingQuote(BigDecimal fee, BigDecimal freeThreshold, BigDecimal remaining) {}
