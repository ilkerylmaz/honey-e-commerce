package com.kovan.shop.common.domain;

import java.time.ZoneId;

/** The shop's days and years are those of Istanbul, wherever the server is (spec F5 §3). */
public final class ShopTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private ShopTime() {}
}
