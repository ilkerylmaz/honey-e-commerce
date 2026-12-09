package com.kovan.shop.common.api.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.RetryAfter;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * In-memory rate limiting with Bucket4j (spec §6.3; single instance assumed). Callers consume a token before their
 * business logic; when the bucket is empty the request fails with 429 RATE_LIMITED and a {@code Retry-After} header.
 *
 * <p>Each policy has its own bounded Caffeine cache of buckets, so keys an attacker controls under one policy (e-mails,
 * addresses) cannot evict the buckets of another. A bucket is dropped once it has not been used for its policy's
 * period: by then it would have refilled completely, so dropping it changes nothing. If a policy's cache is full its
 * least valuable buckets are evicted early, which can only make that limit more lenient, never stricter. Policies are a
 * fixed set of constants, so the map of caches stays small.
 *
 * <p>Keys (IPs, e-mail addresses) are never logged; only the policy name is.
 */
@Component
public class RateLimiter {

    static final long MAX_BUCKETS_PER_POLICY = 50_000;

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    private final Map<RateLimitPolicy, Cache<String, Bucket>> buckets = new ConcurrentHashMap<>();

    /**
     * Takes one request from the bucket of {@code key} under {@code policy}.
     *
     * @throws DomainException 429 RATE_LIMITED with {@code Retry-After} when the limit is reached
     */
    public void consume(RateLimitPolicy policy, String key) {
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(key, "key");
        Bucket bucket = buckets.computeIfAbsent(policy, RateLimiter::newCache).get(key, ignored -> newBucket(policy));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            log.info("Rate limit {} reached", policy.name());
            throw new DomainException(
                    ErrorCodes.RATE_LIMITED,
                    HttpStatus.TOO_MANY_REQUESTS,
                    RetryAfter.headers(Duration.ofNanos(probe.getNanosToWaitForRefill())));
        }
    }

    /** Forgets every bucket. For tests, which share one application context. */
    public void reset() {
        buckets.values().forEach(Cache::invalidateAll);
    }

    private static Cache<String, Bucket> newCache(RateLimitPolicy policy) {
        return Caffeine.newBuilder()
                .maximumSize(MAX_BUCKETS_PER_POLICY)
                .expireAfterAccess(policy.period())
                .build();
    }

    private static Bucket newBucket(RateLimitPolicy policy) {
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(policy.capacity()).refillGreedy(policy.capacity(), policy.period()))
                .build();
    }
}
