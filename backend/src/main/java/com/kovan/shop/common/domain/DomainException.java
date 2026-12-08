package com.kovan.shop.common.domain;

import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

/**
 * A business rule violation. It is rendered as a ProblemDetail with the given status and {@code code}; it carries no
 * user-facing text because the frontend translates the code. Optional headers (for example {@code Retry-After} or a
 * {@code Set-Cookie} that clears a cookie) are added to the error response.
 */
public class DomainException extends RuntimeException {

    private final String code;
    private final HttpStatus status;
    private final HttpHeaders headers;

    public DomainException(String code, HttpStatus status) {
        this(code, status, HttpHeaders.EMPTY);
    }

    public DomainException(String code, HttpStatus status, HttpHeaders headers) {
        super(Objects.requireNonNull(code, "code"));
        this.code = code;
        this.status = Objects.requireNonNull(status, "status");
        this.headers = HttpHeaders.readOnlyHttpHeaders(Objects.requireNonNull(headers, "headers"));
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    public HttpHeaders headers() {
        return headers;
    }
}
