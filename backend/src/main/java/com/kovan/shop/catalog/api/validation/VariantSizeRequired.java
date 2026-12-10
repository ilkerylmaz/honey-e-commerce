package com.kovan.shop.catalog.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * On a {@link SizedVariant}: at least one of {@code weightGrams} and {@code volumeMl} (spec §3 deviations, §6.2,
 * product_variants_size_ck). Otherwise errors[] gets {@code weightGrams} with code VARIANT_SIZE_REQUIRED.
 */
@Documented
@Constraint(validatedBy = VariantSizeRequiredValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface VariantSizeRequired {

    String CODE = "VARIANT_SIZE_REQUIRED";

    /** The field the error is reported on; the form shows it next to the size inputs. */
    String FIELD = "weightGrams";

    String message() default CODE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
