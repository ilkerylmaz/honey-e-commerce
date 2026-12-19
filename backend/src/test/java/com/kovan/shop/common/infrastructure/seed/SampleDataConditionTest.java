package com.kovan.shop.common.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Components with public passwords exist only under the local profile with app.seed.orders true (spec F6 §9). */
class SampleDataConditionTest {

    @SampleData
    static class Component {}

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(Component.class);

    @ParameterizedTest
    @CsvSource({"local,true,1", "local,false,0", "dev,true,0", "prod,true,0", "test,true,0"})
    void onlyLocallyAndOnlyIfTurnedOn(String profile, String property, int beans) {
        runner.withPropertyValues(SampleData.PROPERTY + "=" + property)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .run(context ->
                        assertThat(context.getBeansOfType(Component.class)).hasSize(beans));
    }

    @Test
    void offWithoutTheProperty() {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("local"))
                .run(context -> assertThat(context).doesNotHaveBean(Component.class));
    }
}
