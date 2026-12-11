package com.kovan.shop.catalog.api;

import com.kovan.shop.common.api.ratelimit.ClientAddressKey;
import com.kovan.shop.common.api.ratelimit.RateLimitPolicy;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * Searches are the expensive storefront reads (full text and trigram matching), so a request with {@code q} takes a
 * token from a per-IP bucket: 60 per minute, then 429 RATE_LIMITED with Retry-After. Browsing without {@code q} is not
 * limited. The IP is the direct peer address, IPv6 per /64 network ({@link ClientAddressKey}), as for the auth limits.
 */
@Component
class CatalogRateLimits {

    static final RateLimitPolicy SEARCH_PER_IP = new RateLimitPolicy("catalog-search-ip", 60, Duration.ofMinutes(1));

    private final RateLimiter limiter;

    CatalogRateLimits(RateLimiter limiter) {
        this.limiter = limiter;
    }

    void search(String ip) {
        limiter.consume(SEARCH_PER_IP, ClientAddressKey.of(ip));
    }
}
