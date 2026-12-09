package com.kovan.shop.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetryAfterTest {

    @Test
    void roundsUpToWholeSecondsAndIsAtLeastOne() {
        assertThat(RetryAfter.seconds(Duration.ofSeconds(900))).isEqualTo(900);
        assertThat(RetryAfter.seconds(Duration.ofMillis(899_001))).isEqualTo(900);
        assertThat(RetryAfter.seconds(Duration.ofNanos(1))).isEqualTo(1);
        assertThat(RetryAfter.seconds(Duration.ZERO)).isEqualTo(1);
        assertThat(RetryAfter.seconds(Duration.ofSeconds(-5))).isEqualTo(1);
        assertThat(RetryAfter.headers(Duration.ofMillis(2500)).getFirst("Retry-After"))
                .isEqualTo("3");
    }
}
