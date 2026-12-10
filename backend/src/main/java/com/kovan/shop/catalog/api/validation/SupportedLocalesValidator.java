package com.kovan.shop.catalog.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Map;

public class SupportedLocalesValidator implements ConstraintValidator<SupportedLocales, Map<String, ?>> {

    @Override
    public boolean isValid(Map<String, ?> translations, ConstraintValidatorContext context) {
        return translations == null || translations.keySet().equals(SupportedLocales.LOCALES);
    }
}
