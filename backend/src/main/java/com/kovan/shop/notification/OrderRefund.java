package com.kovan.shop.notification;

import java.math.BigDecimal;

/**
 * What the mails about money that goes back show.
 *
 * @param amount all that was paid
 * @param cardLast4 of the card it goes back to; may be null
 * @param link the order's page in the shop
 */
public record OrderRefund(String orderNumber, BigDecimal amount, String cardLast4, String link) {}
