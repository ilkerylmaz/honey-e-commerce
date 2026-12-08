package com.kovan.shop.identity;

import java.util.UUID;

/**
 * A new account was created (status PENDING_VERIFICATION). Published inside the registration transaction.
 *
 * <p>Hand-off to work package 1.3: a listener in identity creates the e-mail verification token and publishes
 * {@code EmailVerificationRequested}, which notification turns into the mail. This event deliberately carries no token,
 * so it may go through the Spring Modulith event publication registry (spec §8).
 */
public record UserRegistered(UUID userId) {}
