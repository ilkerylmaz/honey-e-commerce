package com.kovan.shop.identity.api.validation;

import com.kovan.shop.identity.application.PasswordPolicy;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Created by Spring's constraint validator factory, which injects the policy. */
class AcceptablePasswordValidator implements ConstraintValidator<AcceptablePassword, PasswordCandidate> {

    private final PasswordPolicy policy;
    private String field = "password";

    AcceptablePasswordValidator(PasswordPolicy policy) {
        this.policy = policy;
    }

    @Override
    public void initialize(AcceptablePassword annotation) {
        this.field = annotation.field();
    }

    @Override
    public boolean isValid(PasswordCandidate candidate, ConstraintValidatorContext context) {
        if (candidate == null) {
            return true;
        }
        return policy.check(candidate.password(), candidate.email())
                .map(code -> {
                    context.disableDefaultConstraintViolation();
                    // The template is the error code; ApiExceptionHandler reports it as errors[].code.
                    context.buildConstraintViolationWithTemplate(code)
                            .addPropertyNode(field)
                            .addConstraintViolation();
                    return false;
                })
                .orElse(true);
    }
}
