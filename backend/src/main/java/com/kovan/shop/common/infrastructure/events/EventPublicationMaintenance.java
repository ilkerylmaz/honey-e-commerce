package com.kovan.shop.common.infrastructure.events;

import java.time.Duration;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Looks after the stored events (shop.event_publication, spec F4 §8). Spring Modulith stores and completes them, marks
 * those it lost track of as failed and gives up after a number of attempts (settings under
 * {@code spring.modulith.events}), but leaves trying again and cleaning up to the application.
 */
@Component
public class EventPublicationMaintenance {

    private static final Duration KEEP_COMPLETED = Duration.ofDays(7);

    private final FailedEventPublications failed;
    private final CompletedEventPublications completed;

    EventPublicationMaintenance(FailedEventPublications failed, CompletedEventPublications completed) {
        this.failed = failed;
        this.completed = completed;
    }

    /** Hands failed events, the oldest first, to their listener again. Does not wait for asynchronous listeners. */
    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    public void retryFailed() {
        failed.resubmit(ResubmissionOptions.defaults());
    }

    /** Abandoned events stay: somebody has to look at them. */
    @Scheduled(fixedDelayString = "P1D", initialDelayString = "PT10M")
    public void deleteCompleted() {
        completed.deletePublicationsOlderThan(KEEP_COMPLETED);
    }
}
