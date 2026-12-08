package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(ShopApplication.class);

    @Test
    void moduleBoundariesHold() {
        modules.verify();
    }

    /**
     * identity calls notification's NotificationApi (spec §8); the reverse would make the modules depend on each other.
     * Notification gets everything it needs (address, name, links) as arguments.
     */
    @Test
    void notificationDoesNotDependOnIdentity() {
        ArchRuleDefinition.noClasses()
                .that()
                .resideInAPackage("com.kovan.shop.notification..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("com.kovan.shop.identity..")
                .check(new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("com.kovan.shop"));
    }

    /** Identity uses only notification's root package (ADR-0010), which Modulith's verify() also enforces. */
    @Test
    void identityUsesNotificationOnlyThroughItsApi() {
        ArchRuleDefinition.noClasses()
                .that()
                .resideInAPackage("com.kovan.shop.identity..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "com.kovan.shop.notification.application..", "com.kovan.shop.notification.infrastructure..")
                .check(new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("com.kovan.shop"));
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
