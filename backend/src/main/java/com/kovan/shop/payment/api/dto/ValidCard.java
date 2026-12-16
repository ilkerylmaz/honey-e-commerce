package com.kovan.shop.payment.api.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * On a {@link StartPaymentRequest}: number, expiry date and CVC can belong to a card (spec F4 §5.8). errors[] gets the
 * field with one of the codes below. A missing field is reported by its own rules, not here.
 */
@Documented
@Constraint(validatedBy = ValidCardValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@interface ValidCard {

    String CARD_NUMBER_INVALID = "CARD_NUMBER_INVALID";

    /** Also for a month or a year that does not exist. */
    String CARD_EXPIRED = "CARD_EXPIRED";

    String CARD_CVC_INVALID = "CARD_CVC_INVALID";

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
