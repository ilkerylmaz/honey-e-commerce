package com.kovan.shop.identity.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

/** Same rule as the users_phone_ck and addresses_phone_ck database checks. */
class PhoneValidator implements ConstraintValidator<Phone, String> {

    private static final Pattern E164_TR = Pattern.compile("\\+90[0-9]{10}");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || value.isEmpty() || E164_TR.matcher(value).matches();
    }
}
