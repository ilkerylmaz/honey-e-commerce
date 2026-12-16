package com.kovan.shop.common.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Where browsers reach this application ({@code APP_BACKEND_URL}); the payment provider sends customers back there.
 * Checked at startup like {@link FrontendProperties}.
 *
 * @param url absolute http(s) URL without user info, query or fragment; a trailing slash is dropped
 * @param requireHttps reject {@code http://} (prod)
 */
@ConfigurationProperties("app.backend")
@Validated
public record BackendProperties(
        @NotBlank @Pattern(regexp = "https?://[^\\s?#@]+") String url, boolean requireHttps) {

    public BackendProperties {
        url = url == null ? null : url.strip().replaceAll("/+$", "");
        // Blank and malformed values are reported by the constraints above.
        if (requireHttps && url != null && url.startsWith("http://")) {
            throw new IllegalArgumentException("app.backend.url (APP_BACKEND_URL) must use https");
        }
    }
}
