package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(ShopApplication.class);

    @Test
    void moduleBoundariesHold() {
        modules.verify();
    }

    /** Without this, verify() would also pass if module detection found nothing. */
    @Test
    void allModulesOfThePlanAreDetected() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "admin",
                        "audit",
                        "cart",
                        "catalog",
                        "common",
                        "identity",
                        "notification",
                        "ordering",
                        "payment",
                        "storage");
        assertThat(modules.getModuleByName("common")).get().matches(ApplicationModule::isOpen);
    }
}
