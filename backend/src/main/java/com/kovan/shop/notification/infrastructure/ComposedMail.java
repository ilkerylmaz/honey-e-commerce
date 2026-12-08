package com.kovan.shop.notification.infrastructure;

/** A rendered mail. {@code text} is the plain-text alternative of {@code html}; both may contain secret links. */
public record ComposedMail(String subject, String text, String html) {

    @Override
    public String toString() {
        return "ComposedMail[content omitted]";
    }
}
