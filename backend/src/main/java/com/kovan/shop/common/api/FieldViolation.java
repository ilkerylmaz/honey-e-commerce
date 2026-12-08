package com.kovan.shop.common.api;

/**
 * One entry of the {@code errors} array of a validation problem. {@code code} is the constraint name ({@code Email},
 * {@code Size}, ...), unless the constraint reported its own code: a violation whose message template is an
 * UPPER_SNAKE_CASE word such as {@code PASSWORD_TOO_SHORT} uses that word as the code.
 */
public record FieldViolation(String field, String code) {}
