package com.kovan.shop.catalog.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class VariantSizeRequiredValidator implements ConstraintValidator<VariantSizeRequired, SizedVariant> {

    @Override
    public boolean isValid(SizedVariant variant, ConstraintValidatorContext context) {
        if (variant == null || variant.weightGrams() != null || variant.volumeMl() != null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        // The template is the error code; ApiExceptionHandler reports it as errors[].code.
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode(VariantSizeRequired.FIELD)
                .addConstraintViolation();
        return false;
    }
}
