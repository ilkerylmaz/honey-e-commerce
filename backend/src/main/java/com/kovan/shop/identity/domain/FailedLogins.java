package com.kovan.shop.identity.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * The login lockout rule of spec §6.1, shared by registered accounts (stored on {@link User}) and unknown e-mails (kept
 * in memory), so that both behave exactly alike:
 *
 * <ul>
 *   <li>A failure counts towards the lock only if it follows the previous failure within {@code duration}; otherwise
 *       the count starts again.
 *   <li>The {@code maxAttempts}-th counted failure locks for {@code duration} and starts the count again.
 * </ul>
 *
 * @param count failures counted so far, below {@code maxAttempts}
 * @param lastFailureAt the time of the last counted failure, or null
 * @param lockedUntil the end of the last lock, or null; a past value means no lock
 */
public record FailedLogins(int count, Instant lastFailureAt, Instant lockedUntil) {

    public static final FailedLogins NONE = new FailedLogins(0, null, null);

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * One more failure at {@code now}; the caller checks {@link #isLocked} first and does not count a failure during a
     * lock. The result {@link #isLocked} at {@code now} exactly when this failure started a lock.
     */
    public FailedLogins register(Instant now, int maxAttempts, Duration duration) {
        // The database keeps microseconds (and would round the rest): truncate here, so that a registered and an
        // unknown
        // e-mail get the very same lock end, and hence the same Retry-After.
        Instant at = now.truncatedTo(ChronoUnit.MICROS);
        boolean windowOver = lastFailureAt == null || !now.isBefore(lastFailureAt.plus(duration));
        int counted = (windowOver ? 0 : count) + 1;
        if (counted >= maxAttempts) {
            return new FailedLogins(0, at, at.plus(duration));
        }
        return new FailedLogins(counted, at, lockedUntil);
    }
}
