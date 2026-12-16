package com.kovan.shop.common.api;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;

/** Where a request came from: the direct peer address for now, as in identity (spec F1 §6.3). */
public final class ClientAddress {

    private ClientAddress() {}

    public static InetAddress of(HttpServletRequest request) {
        return parse(request.getRemoteAddr());
    }

    /** Without the zone of a link-local IPv6 address ({@code fe80::1%eth0}): it means nothing elsewhere. */
    static InetAddress parse(String address) {
        int zone = address.indexOf('%');
        return InetAddress.ofLiteral(zone < 0 ? address : address.substring(0, zone));
    }
}
