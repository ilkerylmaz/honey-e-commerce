package com.kovan.shop.identity.domain;

import java.util.Locale;

/** E-mail addresses are stored and looked up trimmed and lower-case (spec §6.2). */
public final class EmailAddress {

    private EmailAddress() {}

    /** Null stays null, so that validation can report it. */
    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
