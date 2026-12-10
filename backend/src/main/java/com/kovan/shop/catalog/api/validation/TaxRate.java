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
 * A VAT rate in percent: 0, 1, 10 or 20 (spec §3, §6.2, products_tax_rate_ck). Otherwise errors[].code TAX_RATE_INVALID.
 * Null is valid; the field adds {@code @NotNull}.
 */
@Documented
@Constraint(validatedBy = TaxRateValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface TaxRate {

    Set<Integer> RATES = Set.of(0, 1, 10, 20);

    String CODE = "TAX_RATE_INVALID";

    String message() default CODE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
