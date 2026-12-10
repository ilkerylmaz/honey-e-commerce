package com.kovan.shop.catalog.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Set;

/**
 * The keys of a {@code translations} map must be exactly the content locales (ADR-0007, spec §6.1): today only
 * {@code tr}, which is therefore also required. Any other key set fails with errors[].code LOCALE_UNSUPPORTED. Null is
 * valid; the field adds {@code @NotNull}.
 */
@Documented
@Constraint(validatedBy = SupportedLocalesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface SupportedLocales {

    /** The content locales. English joins in Faz 8 (spec §2). */
    Set<String> LOCALES = Set.of("tr");

    String CODE = "LOCALE_UNSUPPORTED";

    String message() default CODE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
