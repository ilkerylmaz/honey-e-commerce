package com.kovan.shop.identity.domain;

/** Stored as text; the values are pinned by the user_tokens_type_ck constraint. */
public enum UserTokenType {
    EMAIL_VERIFY,
    PASSWORD_RESET
}
