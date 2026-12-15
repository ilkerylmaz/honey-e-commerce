package com.kovan.shop.cart.domain;

/** The configured limits of a cart (spec F3 §3 "Adet sınırı"). */
public record CartLimits(int maxQuantityPerLine, int maxLines) {}
