package com.kovan.shop.notification.infrastructure;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Sender settings; the SMTP server itself is configured under {@code spring.mail} ({@code MAIL_HOST}, {@code
 * MAIL_PORT}). Checked at startup.
 *
 * @param from the From header ({@code MAIL_FROM}), for example {@code Kovan <no-reply@kovan.local>}
 */
@ConfigurationProperties("app.mail")
@Validated
public record MailSettings(@NotBlank String from) {

    public MailSettings {
        if (from != null && !from.isBlank()) {
            try {
                new InternetAddress(from, true);
            } catch (AddressException ex) {
                throw new IllegalArgumentException("app.mail.from (MAIL_FROM) is not a valid address", ex);
            }
        }
    }
}
