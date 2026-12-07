package com.kovan.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/**
 * Layering inside a module: api -> application -> domain, with infrastructure on the side. The patterns start at
 * {@code com.kovan} so that the deliberately broken fixtures in {@code com.kovan.archfixtures} are matched too. Empty
 * selections are allowed because most layers have no classes yet; ArchitectureRulesTest proves that each rule can fail.
 */
final class ArchitectureRules {

    private static final String API = "com.kovan..api..";
    private static final String APPLICATION = "com.kovan..application..";
    private static final String DOMAIN = "com.kovan..domain..";
    private static final String INFRASTRUCTURE = "com.kovan..infrastructure..";

    static final ArchRule API_DOES_NOT_USE_INFRASTRUCTURE = noClasses()
            .that()
            .resideInAPackage(API)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(INFRASTRUCTURE)
            .allowEmptyShould(true);

    static final ArchRule APPLICATION_DOES_NOT_USE_API = noClasses()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(API)
            .allowEmptyShould(true);

    static final ArchRule DOMAIN_DOES_NOT_USE_OUTER_LAYERS = noClasses()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(API, APPLICATION, INFRASTRUCTURE)
            .allowEmptyShould(true);

    static final ArchRule INFRASTRUCTURE_DOES_NOT_USE_API = noClasses()
            .that()
            .resideInAPackage(INFRASTRUCTURE)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(API)
            .allowEmptyShould(true);

    static final ArchRule CONTROLLERS_LIVE_IN_API = classes()
            .that()
            .areMetaAnnotatedWith(RestController.class)
            .or()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage(API)
            .allowEmptyShould(true);

    /** Otherwise a repository outside infrastructure would slip past the api rule. */
    static final ArchRule REPOSITORIES_LIVE_IN_INFRASTRUCTURE = classes()
            .that()
            .areAssignableTo(Repository.class)
            .should()
            .resideInAPackage(INFRASTRUCTURE)
            .allowEmptyShould(true);

    /** Jackson 3 is {@code tools.jackson}. The {@code com.fasterxml.jackson.annotation} package is shared and fine. */
    static final ArchRule NO_JACKSON_2 = noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.fasterxml.jackson.core..",
                    "com.fasterxml.jackson.databind..",
                    "com.fasterxml.jackson.dataformat..",
                    "com.fasterxml.jackson.datatype..",
                    "com.fasterxml.jackson.module..");

    private ArchitectureRules() {}
}
