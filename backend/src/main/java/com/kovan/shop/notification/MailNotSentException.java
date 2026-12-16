package com.kovan.shop.notification;

/**
 * The mail server did not take a mail. The message names only the types of the causes, and there is no cause: whoever
 * catches this may log it, and SMTP errors often quote the recipient's address.
 */
public class MailNotSentException extends RuntimeException {

    public MailNotSentException(String message) {
        super(message);
    }
}
