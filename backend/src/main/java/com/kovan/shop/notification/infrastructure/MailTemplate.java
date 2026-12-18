package com.kovan.shop.notification.infrastructure;

/**
 * The mails and their resources: {@code templates/mail/<name>.html}, {@code templates/mail/<name>.txt} and the keys
 * {@code mail.<name>.*} in {@code messages/mail_tr.properties}.
 */
public enum MailTemplate {
    EMAIL_VERIFICATION("email-verification"),
    EXISTING_ACCOUNT("existing-account"),
    PASSWORD_RESET("password-reset"),
    PASSWORD_CHANGED("password-changed"),
    ACCOUNT_LOCKED("account-locked"),
    ORDER_CONFIRMATION("order-confirmation"),
    ORDER_SHIPPED("order-shipped"),
    ORDER_DELIVERED("order-delivered"),
    ORDER_CANCELLED("order-cancelled"),
    ORDER_REFUNDED("order-refunded");

    private final String templateName;

    MailTemplate(String templateName) {
        this.templateName = templateName;
    }

    public String templateName() {
        return templateName;
    }

    String subjectKey() {
        return "mail." + templateName + ".subject";
    }
}
