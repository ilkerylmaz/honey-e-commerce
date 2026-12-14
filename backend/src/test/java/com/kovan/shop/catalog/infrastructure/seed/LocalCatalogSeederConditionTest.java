package com.kovan.shop.catalog.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.kovan.shop.catalog.infrastructure.CategoryRepository;
import com.kovan.shop.catalog.infrastructure.ProductImageRepository;
import com.kovan.shop.catalog.infrastructure.ProductRepository;
import com.kovan.shop.catalog.infrastructure.ProductVariantRepository;
import com.kovan.shop.storage.FileStorage;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;

/** The seeder exists only under the local profile with app.seed.catalog true (spec F2 §12): never under dev, prod or test. */
class LocalCatalogSeederConditionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LocalCatalogSeeder.class)
            .withBean(CategoryRepository.class, () -> mock(CategoryRepository.class))
            .withBean(ProductRepository.class, () -> mock(ProductRepository.class))
            .withBean(ProductVariantRepository.class, () -> mock(ProductVariantRepository.class))
            .withBean(ProductImageRepository.class, () -> mock(ProductImageRepository.class))
            .withBean(FileStorage.class, () -> mock(FileStorage.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
            .withBean(Clock.class, Clock::systemUTC);

    @Test
    void offWithoutTheProperty() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(LocalCatalogSeeder.class));
    }

    @Test
    void offWhenThePropertyIsFalse() {
        runner.withPropertyValues("app.seed.catalog=false")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(LocalCatalogSeeder.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local"})
    void onUnderLocalWhenThePropertyIsTrue(String profile) {
        runner.withPropertyValues("app.seed.catalog=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(LocalCatalogSeeder.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod", "test"})
    void neverOutsideLocal(String profile) {
        runner.withPropertyValues("app.seed.catalog=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(LocalCatalogSeeder.class));
    }
}
