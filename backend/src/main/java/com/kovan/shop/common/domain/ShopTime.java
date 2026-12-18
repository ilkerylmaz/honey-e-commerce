package com.kovan.shop.common.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/** The shop's days and years are those of Istanbul, wherever the server is (spec F5 §3). */
public final class ShopTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    /** Far enough apart to hold everything the shop has stored, and near enough for Postgres to take any day between. */
    private static final LocalDate FIRST_DAY = LocalDate.of(2000, 1, 1);

    private static final LocalDate LAST_DAY = LocalDate.of(9999, 12, 30);

    private ShopTime() {}

    /** When the day begins; for a day that is too far away for the database, when the last possible one does. */
    public static OffsetDateTime startOf(LocalDate day) {
        return within(day).atStartOfDay(ZONE).toOffsetDateTime();
    }

    /** When the day is over, which is when the next one begins. Same limits as {@link #startOf}. */
    public static OffsetDateTime endOf(LocalDate day) {
        return within(day).plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
    }

    private static LocalDate within(LocalDate day) {
        if (day.isBefore(FIRST_DAY)) {
            return FIRST_DAY;
        }
        return day.isAfter(LAST_DAY) ? LAST_DAY : day;
    }
}
