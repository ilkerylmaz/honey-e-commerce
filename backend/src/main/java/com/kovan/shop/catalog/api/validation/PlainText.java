package com.kovan.shop.catalog.api.validation;

import com.kovan.shop.common.domain.FieldValidationException;
import java.util.regex.Pattern;

/**
 * Free text that reaches the database or a page must not carry control or format characters: NUL breaks Postgres
 * (500), bidi and zero-width characters disguise what is shown. Same rule as identity's plain-text fields. Checked in
 * code rather than with {@code @Pattern}, so that the published API contract stays as it is; a violation is reported
 * like one, field code {@value #CODE}.
 */
public final class PlainText {

    public static final String CODE = "Pattern";

    /** Any control (Cc) or format (Cf) character: NUL, other C0/C1 controls, bidi overrides, zero-width marks. */
    private static final Pattern LINE_FORBIDDEN = Pattern.compile("[\\p{Cc}\\p{Cf}]");

    /** The same, but line feeds and tabs are allowed: Markdown descriptions and multi-line notes. */
    private static final Pattern TEXT_FORBIDDEN = Pattern.compile("[\\p{Cc}\\p{Cf}&&[^\\n\\t]]");

    private PlainText() {}

    /** One line of text; null is fine (other rules decide whether it is required). */
    public static boolean isLine(String value) {
        return value == null || !LINE_FORBIDDEN.matcher(value).find();
    }

    /** Text that may span lines; null is fine. */
    public static boolean isText(String value) {
        return value == null || !TEXT_FORBIDDEN.matcher(value).find();
    }

    /** @throws FieldValidationException {@code field} / {@value #CODE} unless {@link #isLine} */
    public static void requireLine(String field, String value) {
        if (!isLine(value)) {
            throw new FieldValidationException(field, CODE);
        }
    }

    /** @throws FieldValidationException {@code field} / {@value #CODE} unless {@link #isText} */
    public static void requireText(String field, String value) {
        if (!isText(value)) {
            throw new FieldValidationException(field, CODE);
        }
    }
}
