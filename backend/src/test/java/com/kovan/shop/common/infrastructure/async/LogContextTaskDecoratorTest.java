package com.kovan.shop.common.infrastructure.async;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class LogContextTaskDecoratorTest {

    private final LogContextTaskDecorator decorator = new LogContextTaskDecorator();
    private final List<String> seen = new ArrayList<>();

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void theTaskSeesTheContextItWasSubmittedWith() {
        MDC.put("requestId", "submitted");
        Runnable task = decorator.decorate(() -> seen.add(MDC.get("requestId")));
        MDC.put("requestId", "worker");

        task.run();

        assertThat(seen).containsExactly("submitted");
        assertThat(MDC.get("requestId")).isEqualTo("worker");
    }

    /** E.g. a scheduled job. A task that fails leaves nothing behind either. */
    @Test
    void aTaskSubmittedWithoutContextHasNone() {
        MDC.clear();
        Runnable task = decorator.decorate(() -> {
            seen.add(MDC.get("requestId"));
            MDC.put("requestId", "left behind");
            throw new IllegalStateException("fails");
        });
        MDC.put("requestId", "worker");

        try {
            task.run();
        } catch (IllegalStateException expected) {
            // The context afterwards is the point of the test.
        }

        assertThat(seen).containsExactly((String) null);
        assertThat(MDC.get("requestId")).isEqualTo("worker");
    }
}
