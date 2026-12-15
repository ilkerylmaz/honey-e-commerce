package com.kovan.shop.cart.api;

import com.kovan.shop.common.api.ratelimit.ClientAddressKey;
import com.kovan.shop.common.api.ratelimit.RateLimitPolicy;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * The preview is the only cart endpoint without a login, so it takes a token from a per-IP bucket (spec F3 §5.4): 120
 * per minute, then 429 RATE_LIMITED with Retry-After. The IP is the direct peer address, as for the other limits.
 */
@Component
class CartRateLimits {

    static final RateLimitPolicy PREVIEW_PER_IP = new RateLimitPolicy("cart-preview-ip", 120, Duration.ofMinutes(1));

    private final RateLimiter limiter;

    CartRateLimits(RateLimiter limiter) {
        this.limiter = limiter;
    }

    void preview(String ip) {
        limiter.consume(PREVIEW_PER_IP, ClientAddressKey.of(ip));
    }
}
