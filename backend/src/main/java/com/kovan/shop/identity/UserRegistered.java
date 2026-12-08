package com.kovan.shop.identity;

import java.util.UUID;

/**
 * A new account was created (status PENDING_VERIFICATION). Published inside the registration transaction; no module
 * listens yet.
 *
 * <p>Not used for the verification mail: identity issues the token and calls the notification module's NotificationApi
 * after commit itself (spec §8), because an event carrying the token would put it into the event publication registry.
 * This event carries no secret, so a later listener may go through the registry.
 */
public record UserRegistered(UUID userId) {}
