package com.kovan.shop.identity.application;

/** A validated registration form; consent to the membership agreement and privacy notice is implied. */
public record RegisterCommand(
        String email, String password, String firstName, String lastName, boolean commercialMessageConsent) {

    @Override
    public String toString() {
        return "RegisterCommand[commercialMessageConsent=" + commercialMessageConsent + "]";
    }
}
