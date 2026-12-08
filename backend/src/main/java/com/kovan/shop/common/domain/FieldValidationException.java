package com.kovan.shop.common.domain;

import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * A field rule that can only be checked in the service, for example one that needs stored data. Rendered exactly like a
 * Bean Validation failure: 400 VALIDATION_FAILED with one {@code errors[]} entry for {@code field}.
 */
public class FieldValidationException extends DomainException {

    private final String field;
    private final String fieldCode;

    public FieldValidationException(String field, String fieldCode) {
        super(ErrorCodes.VALIDATION_FAILED, HttpStatus.BAD_REQUEST);
        this.field = Objects.requireNonNull(field, "field");
        this.fieldCode = Objects.requireNonNull(fieldCode, "fieldCode");
    }

    public String field() {
        return field;
    }

    public String fieldCode() {
        return fieldCode;
    }
}
