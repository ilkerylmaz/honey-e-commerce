package com.kovan.shop.storage.infrastructure;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Which {@link com.kovan.shop.storage.FileStorage} adapter runs ({@code app.storage.provider}, env
 * {@code APP_STORAGE_PROVIDER}). An unknown value stops the application at startup.
 *
 * @param requiredProvider set by a profile that allows only one provider (prod: supabase); any other
 *     {@code provider} stops the application at startup
 */
@ConfigurationProperties("app.storage")
@Validated
public record StorageProperties(@NotNull Provider provider, Provider requiredProvider) {

    /** Not set means local, as in StorageConfig's conditions. */
    public StorageProperties {
        provider = provider == null ? Provider.LOCAL : provider;
        if (requiredProvider != null && provider != requiredProvider) {
            throw new IllegalArgumentException("app.storage.provider (APP_STORAGE_PROVIDER) must be "
                    + requiredProvider.name().toLowerCase() + " in this profile, not "
                    + provider.name().toLowerCase());
        }
    }

    public enum Provider {
        /** Local disk, served under /media (local, dev, test). */
        LOCAL,
        /** Supabase Storage (prod). */
        SUPABASE
    }
}
