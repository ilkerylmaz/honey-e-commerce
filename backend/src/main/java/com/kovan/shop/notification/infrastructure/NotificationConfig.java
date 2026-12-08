package com.kovan.shop.notification.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailSettings.class)
class NotificationConfig {

    /**
     * Fails at startup without an SMTP host. Spring Boot would otherwise create a mail sender for an empty host, and every
     * mail would fail only when sent. prod has no default for MAIL_HOST.
     */
    NotificationConfig(Environment environment) {
        if (!StringUtils.hasText(environment.getProperty("spring.mail.host"))) {
            throw new IllegalStateException("MAIL_HOST (spring.mail.host) must be set");
        }
    }
}
