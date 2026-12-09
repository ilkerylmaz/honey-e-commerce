package com.kovan.shop.common.api.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientAddressKeyTest {

    @Test
    void ipv4StaysAsItIs() {
        assertThat(ClientAddressKey.of("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ClientAddressKey.of("127.0.0.1")).isEqualTo("127.0.0.1");
    }

    @Test
    void ipv4MappedIpv6IsTheIpv4Address() {
        assertThat(ClientAddressKey.of("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
    }

    /** Every address of one /64 shares a bucket; another /64 gets its own. */
    @Test
    void ipv6IsCutToItsSlash64() {
        String key = ClientAddressKey.of("2001:db8:1234:5678:aaaa:bbbb:cccc:dddd");

        assertThat(key).isEqualTo("20010db812345678/64");
        assertThat(ClientAddressKey.of("2001:db8:1234:5678::1")).isEqualTo(key);
        assertThat(ClientAddressKey.of("[2001:db8:1234:5678::2]")).isEqualTo(key);
        assertThat(ClientAddressKey.of("2001:DB8:1234:5678:0:0:0:3")).isEqualTo(key);
        assertThat(ClientAddressKey.of("2001:db8:1234:5679::1")).isNotEqualTo(key);
        assertThat(ClientAddressKey.of("0:0:0:0:0:0:0:1")).isEqualTo("0000000000000000/64");
    }

    /** Not an IP literal: used as given, never resolved through DNS. */
    @Test
    void otherValuesAreUsedAsGiven() {
        assertThat(ClientAddressKey.of("localhost")).isEqualTo("localhost");
        assertThat(ClientAddressKey.of(null)).isEqualTo("unknown");
        assertThat(ClientAddressKey.of("")).isEqualTo("unknown");
    }
}
