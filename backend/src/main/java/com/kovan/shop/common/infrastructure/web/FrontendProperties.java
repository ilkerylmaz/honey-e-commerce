package com.kovan.shop.common.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Where the frontend runs ({@code APP_FRONTEND_URL}); links in e-mails point there. Checked at startup: prod has no
 * default and requires https, so a missing or plain-http value stops the application.
 *
 * @param url absolute http(s) URL without user info, query or fragment; a trailing slash is dropped
 * @param requireHttps reject {@code http://} (prod)
 */
@ConfigurationProperties("app.frontend")
@Validated
public record FrontendProperties(
        @NotBlank @Pattern(regexp = "https?://[^\\s?#@]+") String url, boolean requireHttps) {

    public FrontendProperties {
        url = url == null ? null : url.strip().replaceAll("/+$", "");
        // Blank and malformed values are reported by the constraints above.
        if (requireHttps && url != null && url.startsWith("http://")) {
            throw new IllegalArgumentException("app.frontend.url (APP_FRONTEND_URL) must use https");
        }
    }

    /** A frontend page, for example {@code link("/giris")}; continue with query parameters before building. */
    public UriComponentsBuilder link(String path) {
        return UriComponentsBuilder.fromUriString(url).path(path);
    }
}
