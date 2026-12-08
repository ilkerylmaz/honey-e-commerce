package com.kovan.shop.identity;

import java.util.UUID;

/**
 * Someone tried to register with the e-mail address of an existing account. Nothing was created and the response was
 * the same as for a new address; notification (work package 1.3) tells the owner "you already have an account".
 */
public record RegistrationAttemptedForExistingEmail(UUID userId) {}
