package com.kovan.shop.common.domain;

/**
 * The only form in which an e-mail address may appear in a log (spec §8): the first character of the local part, then
 * {@code ***}, then the domain. {@code ayse@ornek.com} becomes {@code a***@ornek.com}.
 */
public final class EmailMask {

    private static final String HIDDEN = "***";

    private EmailMask() {}

    public static String mask(String email) {
        if (email == null) {
            return HIDDEN;
        }
        String trimmed = email.strip();
        int at = trimmed.lastIndexOf('@');
        if (at <= 0 || at == trimmed.length() - 1) {
            return HIDDEN;
        }
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)) + HIDDEN + trimmed.substring(at);
    }
}
