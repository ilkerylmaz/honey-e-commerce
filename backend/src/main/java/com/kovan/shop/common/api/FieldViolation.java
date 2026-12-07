package com.kovan.shop.common.api;

/** One entry of the {@code errors} array of a validation problem; {@code code} is the constraint name. */
public record FieldViolation(String field, String code) {}
