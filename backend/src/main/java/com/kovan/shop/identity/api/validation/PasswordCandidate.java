package com.kovan.shop.identity.api.validation;

/** A request carrying a new password, checked by {@link AcceptablePassword}. */
public interface PasswordCandidate {

    /** The new password. */
    String password();

    /** The e-mail address of the account, or null if the request does not contain it. */
    String email();
}
