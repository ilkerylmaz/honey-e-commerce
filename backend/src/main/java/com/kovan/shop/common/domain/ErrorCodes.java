package com.kovan.shop.common.domain;

/** Error codes shared by all modules. Keep in sync with docs/api-conventions.md and the frontend tr.json. */
public final class ErrorCodes {

    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String RESOURCE_NOT_FOUND = "RESOURCE_NOT_FOUND";
    public static final String REQUEST_NOT_SUPPORTED = "REQUEST_NOT_SUPPORTED";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String RATE_LIMITED = "RATE_LIMITED";

    public static final String AUTH_INVALID_CREDENTIALS = "AUTH_INVALID_CREDENTIALS";
    public static final String AUTH_TOO_MANY_ATTEMPTS = "AUTH_TOO_MANY_ATTEMPTS";
    public static final String AUTH_UNAUTHENTICATED = "AUTH_UNAUTHENTICATED";
    public static final String AUTH_REFRESH_INVALID = "AUTH_REFRESH_INVALID";
    public static final String AUTH_ACCESS_DENIED = "AUTH_ACCESS_DENIED";
    public static final String AUTH_ACCOUNT_DISABLED = "AUTH_ACCOUNT_DISABLED";
    public static final String AUTH_CSRF_CHECK_FAILED = "AUTH_CSRF_CHECK_FAILED";
    public static final String AUTH_TOKEN_INVALID = "AUTH_TOKEN_INVALID";
    public static final String AUTH_EMAIL_ALREADY_VERIFIED = "AUTH_EMAIL_ALREADY_VERIFIED";
    public static final String AUTH_CURRENT_PASSWORD_INCORRECT = "AUTH_CURRENT_PASSWORD_INCORRECT";

    public static final String ACCOUNT_LAST_ADMIN = "ACCOUNT_LAST_ADMIN";
    public static final String ADDRESS_LIMIT_REACHED = "ADDRESS_LIMIT_REACHED";

    private ErrorCodes() {}
}
