package com.kovan.shop.common.domain;

import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * A business rule violation. It is rendered as a ProblemDetail with the given status and {@code code}; it carries no
 * user-facing text because the frontend translates the code.
 */
public class DomainException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public DomainException(String code, HttpStatus status) {
        super(Objects.requireNonNull(code, "code"));
        this.code = code;
        this.status = Objects.requireNonNull(status, "status");
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }
}
