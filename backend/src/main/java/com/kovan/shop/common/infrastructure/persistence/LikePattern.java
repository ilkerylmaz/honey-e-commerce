package com.kovan.shop.common.infrastructure.persistence;

/** Text a user searches for, as part of a LIKE pattern: {@code LIKE '%' || :text || '%' ESCAPE '!'}. */
public final class LikePattern {

    private static final char ESCAPE = '!';

    private LikePattern() {}

    /** The text is matched literally: the LIKE wildcards and the escape character are escaped. */
    public static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if (ch == ESCAPE || ch == '%' || ch == '_') {
                escaped.append(ESCAPE);
            }
            escaped.append(ch);
        }
        return escaped.toString();
    }
}
