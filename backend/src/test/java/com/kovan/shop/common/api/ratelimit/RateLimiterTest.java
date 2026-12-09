package com.kovan.shop.common.api.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kovan.shop.common.domain.DomainException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class RateLimiterTest {

    private final RateLimiter limiter = new RateLimiter();

    @Test
    void allowsTheCapacityThenFailsWithRetryAfter() {
        RateLimitPolicy policy = new RateLimitPolicy("test", 3, Duration.ofHours(1));
        for (int i = 0; i < 3; i++) {
            limiter.consume(policy, "key");
        }

        assertThatThrownBy(() -> limiter.consume(policy, "key")).isInstanceOfSatisfying(DomainException.class, ex -> {
            assertThat(ex.code()).isEqualTo("RATE_LIMITED");
            assertThat(ex.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            // Gradual refill: one request every 20 minutes, rounded up to whole seconds.
            long seconds = Long.parseLong(ex.headers().getFirst(HttpHeaders.RETRY_AFTER));
            assertThat(seconds).isBetween(1L, 1200L).isGreaterThan(1190L);
        });
    }

    @Test
    void keysAndPoliciesHaveSeparateBuckets() {
        RateLimitPolicy one = new RateLimitPolicy("one", 1, Duration.ofMinutes(1));
        RateLimitPolicy two = new RateLimitPolicy("two", 1, Duration.ofMinutes(1));
        limiter.consume(one, "a");

        assertThatNoException().isThrownBy(() -> limiter.consume(one, "b"));
        assertThatNoException().isThrownBy(() -> limiter.consume(two, "a"));
        assertThatThrownBy(() -> limiter.consume(one, "a")).isInstanceOf(DomainException.class);
    }

    @Test
    void resetForgetsEveryBucket() {
        RateLimitPolicy policy = new RateLimitPolicy("reset", 1, Duration.ofMinutes(1));
        limiter.consume(policy, "a");
        limiter.reset();

        assertThatNoException().isThrownBy(() -> limiter.consume(policy, "a"));
    }

    @Test
    void policyNeedsAPositiveCapacityAndPeriod() {
        assertThatThrownBy(() -> new RateLimitPolicy("x", 0, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitPolicy("x", 1, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
