package com.kovan.shop.notification;

import com.kovan.shop.common.domain.EmailMask;
import java.util.Objects;

/**
 * Who receives a mail.
 *
 * @param email the address, already validated by the caller
 * @param firstName used in the greeting; null gives a greeting without a name
 */
public record MailRecipient(String email, String firstName) {

    public MailRecipient {
        Objects.requireNonNull(email, "email");
    }

    /** Masked, so that a recipient that ends up in a log message does not leak the address. */
    @Override
    public String toString() {
        return "MailRecipient[" + EmailMask.mask(email) + "]";
    }
}
