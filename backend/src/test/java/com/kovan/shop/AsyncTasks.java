package com.kovan.shop;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.core.task.TaskDecorator;

/**
 * Counts the tasks submitted to Spring Boot's applicationTaskExecutor that have not finished yet. Boot applies a unique
 * TaskDecorator bean to that executor, and the decorator runs on submission, in the submitting thread: when a request
 * has returned, its after-commit mails are already counted. So {@link #awaitIdle()} makes "no mail was sent" checkable
 * without sleeping.
 */
public final class AsyncTasks implements TaskDecorator {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final AtomicInteger inFlight = new AtomicInteger();

    @Override
    public Runnable decorate(Runnable task) {
        inFlight.incrementAndGet();
        return () -> {
            try {
                task.run();
            } finally {
                synchronized (this) {
                    inFlight.decrementAndGet();
                    notifyAll();
                }
            }
        };
    }

    public synchronized void awaitIdle() {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        try {
            while (inFlight.get() > 0) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    throw new AssertionError("async tasks still running after " + TIMEOUT);
                }
                wait(Math.max(1, left / 1_000_000));
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
