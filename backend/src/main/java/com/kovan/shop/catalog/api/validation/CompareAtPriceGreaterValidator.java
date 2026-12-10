package com.kovan.shop.catalog.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CompareAtPriceGreaterValidator implements ConstraintValidator<CompareAtPriceGreater, PricedVariant> {

    @Override
    public boolean isValid(PricedVariant variant, ConstraintValidatorContext context) {
        if (variant == null
                || variant.price() == null
                || variant.compareAtPrice() == null
                || variant.compareAtPrice().compareTo(variant.price()) > 0) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        // The template is the error code; ApiExceptionHandler reports it as errors[].code.
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode(CompareAtPriceGreater.FIELD)
                .addConstraintViolation();
        return false;
    }
}
