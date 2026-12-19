package com.kovan.shop.common.infrastructure.async;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Turns on {@code @Async}. Without an AsyncConfigurer of our own, Spring Boot routes {@code @Async} methods to its
 * auto-configured {@code applicationTaskExecutor} (settings under {@code spring.task.execution}), to which it also
 * applies every {@link TaskDecorator} bean.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig {

    @Bean
    TaskDecorator logContextTaskDecorator() {
        return new LogContextTaskDecorator();
    }
}
