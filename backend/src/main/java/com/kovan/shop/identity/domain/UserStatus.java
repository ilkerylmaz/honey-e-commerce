package com.kovan.shop.identity.domain;

/** Stored as text; the values are pinned by the users_status_ck constraint. */
public enum UserStatus {
    PENDING_VERIFICATION,
    ACTIVE,
    BANNED,
    DELETED
}
