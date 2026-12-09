package com.kovan.shop.identity.application;

/**
 * A partial profile change (PATCH /me). A null field stays as it is. An empty {@code phone} clears the phone.
 * Validated by the caller.
 */
public record ProfileUpdate(String firstName, String lastName, String phone, Boolean commercialMessageConsent) {

    @Override
    public String toString() {
        return "ProfileUpdate[personal data omitted]";
    }
}
