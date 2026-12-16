package com.kovan.shop.ordering.api;

import com.kovan.shop.common.api.ratelimit.RateLimitPolicy;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Request limits of checkout (spec F4 §5.8): 429 RATE_LIMITED with Retry-After. */
@Component
class OrderingRateLimits {

    static final RateLimitPolicy CHECKOUT_PER_USER = new RateLimitPolicy("checkout-user", 20, Duration.ofMinutes(15));

    private final RateLimiter limiter;

    OrderingRateLimits(RateLimiter limiter) {
        this.limiter = limiter;
    }

    void checkout(UUID userId) {
        limiter.consume(CHECKOUT_PER_USER, userId.toString());
    }
}
