package com.kovan.shop.ordering.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

/** The number customers see, e.g. {@code KV-2026-000123} (spec F4 §4.1). */
public final class OrderNumber {

    private static final ZoneId SHOP_ZONE = ZoneId.of("Europe/Istanbul");

    private OrderNumber() {}

    /** @param sequence grows over the years, so the number is unique even without the year */
    public static String of(Instant placedAt, long sequence) {
        return String.format(
                Locale.ROOT, "KV-%d-%06d", placedAt.atZone(SHOP_ZONE).getYear(), sequence);
    }
}
