package com.kovan.shop.catalog.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class TaxRateValidator implements ConstraintValidator<TaxRate, Integer> {

    @Override
    public boolean isValid(Integer rate, ConstraintValidatorContext context) {
        return rate == null || TaxRate.RATES.contains(rate);
    }
}
