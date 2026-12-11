package com.kovan.shop.storage.infrastructure;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The local disk adapter ({@code app.storage.provider=local}). Bound and checked only when that provider is selected.
 *
 * @param root folder of the files; relative to the working directory, so {@code uploads} is {@code backend/uploads/}
 *     (git-ignored) when the backend runs from {@code backend/}
 * @param publicBaseUrl absolute URL of the backend's {@code /media} path, without a trailing slash, e.g.
 *     {@code http://localhost:8080/media}; a file's URL is this plus {@code /<key>}
 */
@ConfigurationProperties("app.storage.local")
@Validated
public record LocalStorageProperties(
        @NotBlank String root,
        @NotBlank @Pattern(regexp = "https?://[^\\s?#@]+") String publicBaseUrl) {

    public LocalStorageProperties {
        publicBaseUrl = publicBaseUrl == null ? null : publicBaseUrl.strip().replaceAll("/+$", "");
    }
}
