package com.kovan.shop.storage.infrastructure;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Supabase Storage ({@code app.storage.provider=supabase}, the prod default). Bound and checked only when that
 * provider is selected, so a missing value stops the application at startup.
 *
 * @param url the project URL ({@code SUPABASE_URL}), e.g. {@code https://<ref>.supabase.co}; https only, a trailing
 *     slash is dropped
 * @param bucket a public bucket ({@code SUPABASE_STORAGE_BUCKET}, default {@code product-images})
 * @param serviceKey the service role key ({@code SUPABASE_SERVICE_ROLE_KEY}); a secret, never logged or printed
 */
@ConfigurationProperties("app.storage.supabase")
@Validated
public record SupabaseStorageProperties(
        @NotBlank @Pattern(regexp = "https://[^\\s?#@/]+(/[^\\s?#@]*)?")
        String url,

        @NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,62}")
        String bucket,

        @NotBlank String serviceKey,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {

    public SupabaseStorageProperties {
        url = url == null ? null : url.strip().replaceAll("/+$", "");
        serviceKey = serviceKey == null ? null : serviceKey.strip();
    }

    /** Without the service key: records print every component otherwise. */
    @Override
    public String toString() {
        return "SupabaseStorageProperties[url=" + url + ", bucket=" + bucket + ", serviceKey=***, connectTimeout="
                + connectTimeout + ", readTimeout=" + readTimeout + "]";
    }
}
