package com.kovan.shop.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** The lockout rule of spec §6.1, shared by registered and unknown e-mails. */
class FailedLoginsTest {

    private static final Duration LOCK = Duration.ofMinutes(15);
    private static final Instant T0 = Instant.parse("2026-12-09T10:00:00.123456789Z");

    @Test
    void fifthFailureWithinTheWindowLocks() {
        FailedLogins failures = FailedLogins.NONE;
        for (int i = 0; i < 4; i++) {
            failures = failures.register(T0.plus(Duration.ofMinutes(14L * i)), 5, LOCK);
            assertThat(failures.isLocked(T0.plus(Duration.ofMinutes(14L * i)))).isFalse();
        }
        Instant fifth = T0.plus(Duration.ofMinutes(56));
        failures = failures.register(fifth, 5, LOCK);

        assertThat(failures.isLocked(fifth)).isTrue();
        assertThat(failures.count()).isZero();
        assertThat(failures.lockedUntil())
                .isEqualTo(Instant.parse("2026-12-09T10:56:00.123456Z").plus(LOCK));
        assertThat(failures.isLocked(failures.lockedUntil())).isFalse();
    }

    @Test
    void aFailureAfterTheWindowStartsTheCountAgain() {
        FailedLogins failures = FailedLogins.NONE;
        for (int i = 0; i < 4; i++) {
            failures = failures.register(T0, 5, LOCK);
        }
        failures = failures.register(T0.plus(LOCK), 5, LOCK);

        assertThat(failures.count()).isEqualTo(1);
        assertThat(failures.isLocked(T0.plus(LOCK))).isFalse();
    }

    @Test
    void theCountStartsAgainAfterALock() {
        FailedLogins failures = FailedLogins.NONE;
        for (int i = 0; i < 5; i++) {
            failures = failures.register(T0, 5, LOCK);
        }
        failures = failures.register(T0.plus(LOCK), 5, LOCK);

        assertThat(failures.count()).isEqualTo(1);
        assertThat(failures.isLocked(T0.plus(LOCK))).isFalse();
    }
}
