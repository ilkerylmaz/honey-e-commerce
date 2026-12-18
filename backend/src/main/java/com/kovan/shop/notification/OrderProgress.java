package com.kovan.shop.notification;

/**
 * What the mails about a parcel show.
 *
 * @param carrier may be null, like the tracking number
 * @param link the order's page in the shop
 */
public record OrderProgress(String orderNumber, String carrier, String trackingNumber, String link) {}
