package com.kovan.shop.common.api.ratelimit;

import java.time.Duration;
import java.util.Objects;

/**
 * At most {@code capacity} requests per {@code period} for one key (an IP, a user id, an e-mail). The bucket refills
 * gradually: after the limit is reached, one more request is allowed every {@code period / capacity}.
 *
 * @param name identifies the limit in bucket keys and logs, e.g. {@code login-ip}
 */
public record RateLimitPolicy(String name, long capacity, Duration period) {

    public RateLimitPolicy {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(period, "period");
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity of " + name + " must be positive");
        }
        if (period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("period of " + name + " must be positive");
        }
    }
}
