package com.kovan.shop.storage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.storage.FileStorage;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** app.storage.provider picks the adapter, and only that adapter's settings must be valid. */
class StorageConfigTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(StorageConfig.class);

    private static final String[] LOCAL = {
        "app.storage.local.root=target/storage-config-test",
        "app.storage.local.public-base-url=http://localhost:8080/media"
    };

    @Test
    void localIsTheDefault() {
        runner.withPropertyValues(LOCAL).run(context -> {
            assertThat(context).hasSingleBean(FileStorage.class);
            assertThat(context.getBean(FileStorage.class)).isInstanceOf(LocalFileStorage.class);
        });
    }

    @Test
    void localDoesNotNeedSupabaseSettings() {
        runner.withPropertyValues(LOCAL)
                .withPropertyValues("app.storage.provider=local", "app.storage.supabase.url=")
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(LocalFileStorage.class));
    }

    @Test
    void localNeedsAnAbsoluteBaseUrl() {
        runner.withPropertyValues("app.storage.local.root=uploads", "app.storage.local.public-base-url=/media")
                .run(context -> assertThat(context).getFailure().hasStackTraceContaining("app.storage.local"));
    }

    @Test
    void supabaseIsSelectedByProvider() {
        runner.withPropertyValues(
                        "app.storage.provider=supabase",
                        "app.storage.supabase.url=https://project.supabase.example",
                        "app.storage.supabase.bucket=product-images",
                        "app.storage.supabase.service-key=key",
                        "app.storage.supabase.connect-timeout=5s",
                        "app.storage.supabase.read-timeout=30s")
                .run(context -> {
                    assertThat(context).hasSingleBean(FileStorage.class);
                    assertThat(context.getBean(FileStorage.class)).isInstanceOf(SupabaseFileStorage.class);
                    // No local folder is served.
                    assertThat(context).doesNotHaveBean(LocalFileStorage.class);
                });
    }

    @Test
    void supabaseFailsFastWithoutItsSettings() {
        runner.withPropertyValues("app.storage.provider=supabase", "app.storage.supabase.service-key=very-secret")
                .run(context -> {
                    assertThat(context).getFailure().hasStackTraceContaining("app.storage.supabase");
                    assertThat(context)
                            .getFailure()
                            .satisfies(ex -> assertThat(ex.toString()).doesNotContain("very-secret"));
                });
    }

    @Test
    void unknownProviderFailsFast() {
        runner.withPropertyValues(LOCAL)
                .withPropertyValues("app.storage.provider=s3")
                .run(context -> assertThat(context).getFailure().hasStackTraceContaining("app.storage"));
    }

    /** prod sets required-provider=supabase, so a stray APP_STORAGE_PROVIDER=local cannot take over. */
    @Test
    void requiredProviderRefusesAnyOther() {
        runner.withPropertyValues(LOCAL)
                .withPropertyValues("app.storage.provider=local", "app.storage.required-provider=supabase")
                .run(context -> assertThat(context)
                        .getFailure()
                        .hasStackTraceContaining("app.storage.provider (APP_STORAGE_PROVIDER) must be supabase"));
    }
}
