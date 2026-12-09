package com.kovan.shop.common.domain;

import java.time.Duration;
import org.springframework.http.HttpHeaders;

/** The {@code Retry-After} header of a 429 response: whole seconds, rounded up, at least 1. */
public final class RetryAfter {

    private RetryAfter() {}

    public static long seconds(Duration wait) {
        long seconds = wait.getSeconds() + (wait.getNano() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }

    public static HttpHeaders headers(Duration wait) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds(wait)));
        return headers;
    }
}
