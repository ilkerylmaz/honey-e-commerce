package com.kovan.shop.identity.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The password policy of spec §6.2 on a {@link PasswordCandidate}. Violations are reported on the field named by {@link
 * #field()} with the codes PASSWORD_TOO_SHORT, PASSWORD_TOO_LONG or PASSWORD_TOO_COMMON (see FieldViolation).
 */
@Documented
@Constraint(validatedBy = AcceptablePasswordValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface AcceptablePassword {

    String message() default "PASSWORD_TOO_COMMON";

    /** The request field that holds the password. */
    String field() default "password";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
