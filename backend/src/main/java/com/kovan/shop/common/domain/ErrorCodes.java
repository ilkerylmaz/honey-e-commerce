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
    public static final String USER_SELF_CHANGE = "USER_SELF_CHANGE";
    public static final String USER_STATUS_CONFLICT = "USER_STATUS_CONFLICT";
    public static final String ADDRESS_LIMIT_REACHED = "ADDRESS_LIMIT_REACHED";

    public static final String PRODUCT_SLUG_TAKEN = "PRODUCT_SLUG_TAKEN";
    public static final String CATEGORY_SLUG_TAKEN = "CATEGORY_SLUG_TAKEN";
    public static final String SKU_TAKEN = "SKU_TAKEN";
    public static final String VARIANT_DUPLICATE = "VARIANT_DUPLICATE";
    public static final String CATEGORY_NOT_EMPTY = "CATEGORY_NOT_EMPTY";
    public static final String PRODUCT_NO_ACTIVE_VARIANT = "PRODUCT_NO_ACTIVE_VARIANT";
    public static final String IMAGE_LIMIT_REACHED = "IMAGE_LIMIT_REACHED";
    public static final String IMAGE_UNSUPPORTED_TYPE = "IMAGE_UNSUPPORTED_TYPE";
    public static final String IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE";
    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";

    public static final String CART_ITEM_UNAVAILABLE = "CART_ITEM_UNAVAILABLE";
    public static final String CART_ITEM_OUT_OF_STOCK = "CART_ITEM_OUT_OF_STOCK";
    public static final String CART_LINE_LIMIT_REACHED = "CART_LINE_LIMIT_REACHED";
    public static final String FAVORITE_LIMIT_REACHED = "FAVORITE_LIMIT_REACHED";

    public static final String CHECKOUT_EMAIL_NOT_VERIFIED = "CHECKOUT_EMAIL_NOT_VERIFIED";
    public static final String CHECKOUT_CART_EMPTY = "CHECKOUT_CART_EMPTY";
    public static final String CHECKOUT_TOTAL_CHANGED = "CHECKOUT_TOTAL_CHANGED";
    public static final String CHECKOUT_TOO_MANY_UNPAID_ORDERS = "CHECKOUT_TOO_MANY_UNPAID_ORDERS";
    public static final String IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED";
    public static final String ORDER_INVALID_TRANSITION = "ORDER_INVALID_TRANSITION";
    public static final String ORDER_NOT_PAYABLE = "ORDER_NOT_PAYABLE";
    public static final String PAYMENT_IN_PROGRESS = "PAYMENT_IN_PROGRESS";
    public static final String PAYMENT_ALREADY_STARTED = "PAYMENT_ALREADY_STARTED";
    public static final String PAYMENT_CARD_REJECTED = "PAYMENT_CARD_REJECTED";
    public static final String PAYMENT_PROVIDER_UNAVAILABLE = "PAYMENT_PROVIDER_UNAVAILABLE";

    public static final String REFUND_IN_PROGRESS = "REFUND_IN_PROGRESS";
    public static final String REFUND_PROVIDER_MISMATCH = "REFUND_PROVIDER_MISMATCH";
    public static final String REFUND_NOT_OPEN = "REFUND_NOT_OPEN";
    public static final String REFUND_PARTLY_DONE = "REFUND_PARTLY_DONE";

    private ErrorCodes() {}
}
