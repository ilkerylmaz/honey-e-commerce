package com.kovan.shop.identity.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A Türkiye phone number as stored (spec §6.2): {@code +90} and 10 digits, nothing else; the frontend converts
 * {@code 05xx...} input. Null and the empty string are valid (the profile clears the phone with ""); fields that require
 * a phone add {@code @NotBlank}. errors[].code is {@code Phone}.
 */
@Documented
@Constraint(validatedBy = PhoneValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Phone {

    String message() default "{com.kovan.shop.identity.api.validation.Phone.message}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
