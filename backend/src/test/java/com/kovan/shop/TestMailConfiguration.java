package com.kovan.shop;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Integration tests record mails instead of sending them (Spring Boot's JavaMailSender backs off when this bean exists),
 * but they keep the real asynchronous dispatch on applicationTaskExecutor. {@link AsyncTasks} lets them wait for it.
 * MailpitDeliveryTest switches the recorder off with {@code test.mail.record=false} to send over real SMTP.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestMailConfiguration {

    @Bean
    @ConditionalOnProperty(name = "test.mail.record", havingValue = "true", matchIfMissing = true)
    RecordingMailSender recordingMailSender() {
        return new RecordingMailSender();
    }

    @Bean
    AsyncTasks asyncTasks() {
        return new AsyncTasks();
    }
}
