package com.kovan.shop.identity.domain;

/** Stored as text; the values are pinned by the user_consents_type_ck constraint. */
public enum ConsentType {
    MEMBERSHIP_AGREEMENT,
    PRIVACY_NOTICE,
    COMMERCIAL_MESSAGE
}
