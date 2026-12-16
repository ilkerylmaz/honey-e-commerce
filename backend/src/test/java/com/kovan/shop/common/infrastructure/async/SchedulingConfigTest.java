package com.kovan.shop.common.infrastructure.async;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;

/** Tests run without jobs (application-test.yml), so nothing else would notice if they were off everywhere. */
class SchedulingConfigTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(
                    AutoConfigurations.of(TaskExecutionAutoConfiguration.class, TaskSchedulingAutoConfiguration.class))
            .withUserConfiguration(AsyncConfig.class, SchedulingConfig.class, Work.class);

    @Test
    void jobsRunByDefault() {
        context.run(running -> assertThat(running.getBean(Work.class).ran().await(5, TimeUnit.SECONDS))
                .isTrue());
    }

    @Test
    void jobsCanBeTurnedOff() {
        context.withPropertyValues("app.scheduling.enabled=false")
                .run(running -> assertThat(running.getBean(Work.class).ran().await(200, TimeUnit.MILLISECONDS))
                        .isFalse());
    }

    /** A second executor in the context must not take the mails over: it has one thread and no bounded queue. */
    @Test
    void asyncWorkKeepsItsOwnThreads() {
        context.run(
                running -> assertThat(running.getBean(Work.class).threadName().get(5, TimeUnit.SECONDS))
                        .startsWith("task-"));
    }

    static class Work {

        private final CountDownLatch ran = new CountDownLatch(1);

        /** Not the field: the bean is a proxy because of {@code @Async}. */
        CountDownLatch ran() {
            return ran;
        }

        @Scheduled(fixedDelay = 10)
        void job() {
            ran.countDown();
        }

        @Async
        CompletableFuture<String> threadName() {
            return CompletableFuture.completedFuture(Thread.currentThread().getName());
        }
    }
}
