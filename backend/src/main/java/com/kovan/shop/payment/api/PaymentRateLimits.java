package com.kovan.shop.payment.api;

import com.kovan.shop.common.api.ratelimit.ClientAddressKey;
import com.kovan.shop.common.api.ratelimit.RateLimitPolicy;
import com.kovan.shop.common.api.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Request limits of payments (spec F4 §5.8): 429 RATE_LIMITED with Retry-After. */
@Component
class PaymentRateLimits {

    /** Against trying out stolen cards. */
    static final RateLimitPolicy START_PER_USER = new RateLimitPolicy("payment-user", 10, Duration.ofMinutes(15));

    static final RateLimitPolicy IGNORED_CALLBACK_PER_IP =
            new RateLimitPolicy("payment-callback-ip", 60, Duration.ofMinutes(1));

    private final RateLimiter limiter;

    PaymentRateLimits(RateLimiter limiter) {
        this.limiter = limiter;
    }

    void start(UUID userId) {
        limiter.consume(START_PER_USER, userId.toString());
    }

    void ignoredCallback(String clientAddress) {
        limiter.consume(IGNORED_CALLBACK_PER_IP, ClientAddressKey.of(clientAddress));
    }
}
