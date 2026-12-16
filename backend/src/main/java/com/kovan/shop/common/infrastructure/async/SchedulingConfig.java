package com.kovan.shop.common.infrastructure.async;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on {@code @Scheduled}. Jobs run on Spring Boot's {@code taskScheduler}, a few at a time; {@code @Async} work keeps
 * its own {@code applicationTaskExecutor} (see {@link AsyncConfig}). Off in tests, which call the jobs themselves.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "app.scheduling.enabled", matchIfMissing = true)
@EnableScheduling
public class SchedulingConfig {}
