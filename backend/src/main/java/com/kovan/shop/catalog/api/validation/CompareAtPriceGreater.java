package com.kovan.shop.catalog.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * On a {@link PricedVariant}: {@code compareAtPrice} is empty or greater than {@code price} (spec §6.2,
 * product_variants_compare_at_price_ck). Otherwise errors[] gets {@code compareAtPrice} with code
 * COMPARE_AT_PRICE_NOT_GREATER. Not checked while {@code price} is missing; its own rules report that.
 */
@Documented
@Constraint(validatedBy = CompareAtPriceGreaterValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CompareAtPriceGreater {

    String CODE = "COMPARE_AT_PRICE_NOT_GREATER";

    String FIELD = "compareAtPrice";

    String message() default CODE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
