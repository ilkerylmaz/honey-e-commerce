package com.kovan.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ArchitectureRulesTest {

    private static final JavaClasses APPLICATION_CODE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.kovan.shop");

    private static final JavaClasses VIOLATIONS = new ClassFileImporter().importPackages("com.kovan.archfixtures");

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    void applicationCodeFollowsTheRule(String name, ArchRule rule) {
        assertThat(APPLICATION_CODE).isNotEmpty();
        rule.check(APPLICATION_CODE);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    void ruleDetectsItsViolationFixture(String name, ArchRule rule) {
        assertThat(rule.evaluate(VIOLATIONS).hasViolation()).isTrue();
    }

    /** Both mapping styles are caught, and a protected handler in the same class is not reported. */
    @Test
    void adminRuleFindsClassAndMethodLevelMappings() {
        String report = ArchitectureRules.ADMIN_ENDPOINTS_CHECK_PERMISSIONS
                .evaluate(VIOLATIONS)
                .getFailureReport()
                .toString();

        assertThat(report)
                .contains("UnprotectedAdminController.list()")
                .contains("/api/v1/admin/things")
                .contains("UnprotectedAdminMethodController.reports()")
                .doesNotContain("UnprotectedAdminController.create()");
    }

    static Stream<Arguments> rules() {
        return Stream.of(
                Arguments.of("api does not use infrastructure", ArchitectureRules.API_DOES_NOT_USE_INFRASTRUCTURE),
                Arguments.of("application does not use api", ArchitectureRules.APPLICATION_DOES_NOT_USE_API),
                Arguments.of("domain does not use outer layers", ArchitectureRules.DOMAIN_DOES_NOT_USE_OUTER_LAYERS),
                Arguments.of("infrastructure does not use api", ArchitectureRules.INFRASTRUCTURE_DOES_NOT_USE_API),
                Arguments.of("controllers live in api", ArchitectureRules.CONTROLLERS_LIVE_IN_API),
                Arguments.of(
                        "repositories live in infrastructure", ArchitectureRules.REPOSITORIES_LIVE_IN_INFRASTRUCTURE),
                Arguments.of("no Jackson 2", ArchitectureRules.NO_JACKSON_2),
                Arguments.of("admin endpoints check permissions", ArchitectureRules.ADMIN_ENDPOINTS_CHECK_PERMISSIONS));
    }
}
