package com.kovan.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.data.repository.Repository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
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

    private static final String ADMIN_PATH = "/api/v1/admin";

    /**
     * Admin endpoints check their own permission (PLAN §7.3, api-conventions). SecurityConfig only demands some admin
     * permission for /api/v1/admin/**; this rule makes sure no handler relies on that alone. A class-level
     * {@code @PreAuthorize} counts.
     */
    static final ArchRule ADMIN_ENDPOINTS_CHECK_PERMISSIONS = methods()
            .that()
            .arePublic()
            .and(handleRequestsUnder(ADMIN_PATH))
            .should(beAuthorizedWith(PreAuthorize.class))
            .allowEmptyShould(true);

    private static DescribedPredicate<JavaMethod> handleRequestsUnder(String prefix) {
        return DescribedPredicate.describe(
                "handle requests under " + prefix,
                method -> handlerPaths(method).stream()
                        .anyMatch(path -> path.equals(prefix) || path.startsWith(prefix + "/")));
    }

    /** Full paths of a handler method: class-level mapping paths combined with the method's own. Empty if no handler. */
    private static List<String> handlerPaths(JavaMethod method) {
        List<String> methodPaths = mappingPaths(method);
        if (methodPaths == null) {
            return List.of();
        }
        List<String> classPaths = mappingPaths(method.getOwner());
        List<String> prefixes = classPaths == null || classPaths.isEmpty() ? List.of("") : classPaths;
        List<String> suffixes = methodPaths.isEmpty() ? List.of("") : methodPaths;
        List<String> paths = new ArrayList<>();
        for (String prefix : prefixes) {
            for (String suffix : suffixes) {
                paths.add(join(prefix, suffix));
            }
        }
        return paths;
    }

    /** The paths of the element's (possibly composed, e.g. @GetMapping) request mapping, or null if it has none. */
    private static List<String> mappingPaths(CanBeAnnotated element) {
        List<String> paths = null;
        for (JavaAnnotation<?> annotation : annotations(element)) {
            boolean mapping = annotation.getRawType().isEquivalentTo(RequestMapping.class)
                    || annotation.getRawType().isMetaAnnotatedWith(RequestMapping.class);
            if (mapping) {
                paths = paths == null ? new ArrayList<>() : paths;
                paths.addAll(stringValues(annotation, "value"));
                paths.addAll(stringValues(annotation, "path"));
            }
        }
        return paths;
    }

    private static List<? extends JavaAnnotation<?>> annotations(CanBeAnnotated element) {
        if (element instanceof JavaMethod method) {
            return List.copyOf(method.getAnnotations());
        }
        if (element instanceof com.tngtech.archunit.core.domain.JavaClass type) {
            return List.copyOf(type.getAnnotations());
        }
        return List.of();
    }

    private static List<String> stringValues(JavaAnnotation<?> annotation, String attribute) {
        return annotation
                .get(attribute)
                .map(value -> value instanceof String[] array ? Arrays.asList(array) : List.<String>of())
                .orElse(List.of());
    }

    private static String join(String prefix, String suffix) {
        String combined = Stream.of(prefix, suffix)
                .filter(part -> !part.isEmpty())
                .map(part -> part.startsWith("/") ? part : "/" + part)
                .reduce("", String::concat);
        return combined.replaceAll("/+", "/");
    }

    private static ArchCondition<JavaMethod> beAuthorizedWith(Class<? extends java.lang.annotation.Annotation> type) {
        return new ArchCondition<>("be annotated with @" + type.getSimpleName() + " (on the method or its class)") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean authorized = method.isMetaAnnotatedWith(type)
                        || method.isAnnotatedWith(type)
                        || method.getOwner().isAnnotatedWith(type)
                        || method.getOwner().isMetaAnnotatedWith(type);
                if (!authorized) {
                    events.add(SimpleConditionEvent.violated(
                            method,
                            method.getFullName() + " handles " + handlerPaths(method) + " without @"
                                    + type.getSimpleName()));
                }
            }
        };
    }

    private ArchitectureRules() {}
}
