package com.kovan.shop.common.api.ratelimit;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.HexFormat;

/**
 * The rate limit key of a client address. An IPv6 client usually controls a whole /64 network, so an IPv6 address is cut
 * to its /64 prefix; otherwise a single client could rotate through addresses and get a fresh bucket each time. IPv4
 * (and IPv4-mapped IPv6) addresses stay as they are.
 *
 * <p>Parsed as a literal only, never resolved: no DNS lookup, whatever the input. Something that is not an IP literal
 * is used as given.
 */
public final class ClientAddressKey {

    private static final int PREFIX_BYTES = 8;

    private ClientAddressKey() {}

    public static String of(String address) {
        if (address == null || address.isBlank()) {
            return "unknown";
        }
        InetAddress parsed;
        try {
            parsed = InetAddress.ofLiteral(address.strip());
        } catch (IllegalArgumentException ex) {
            return address;
        }
        if (parsed instanceof Inet6Address) {
            byte[] prefix = new byte[PREFIX_BYTES];
            System.arraycopy(parsed.getAddress(), 0, prefix, 0, PREFIX_BYTES);
            return HexFormat.of().formatHex(prefix) + "/64";
        }
        return parsed.getHostAddress();
    }
}
