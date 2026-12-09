package com.kovan.shop.identity.api.validation;

/**
 * The rule for first and last names (spec §6.2), shared by registration and the profile. Names appear in mails to the
 * account. No digits, URLs, line breaks or markup: an attacker must not be able to put text into a genuine mail.
 */
public final class PersonName {

    /** Letters of any script with their marks, spaces and {@code . ' -}. Empty is left to the size rules. */
    public static final String PATTERN = "[\\p{L}\\p{M} .'-]*";

    /** errors[].code of a name with other characters. */
    public static final String INVALID_CHARACTERS = "NAME_INVALID_CHARACTERS";

    public static final int MAX_LENGTH = 50;

    private PersonName() {}

    /** Names are trimmed before validation. */
    public static String strip(String name) {
        return name == null ? null : name.strip();
    }
}
