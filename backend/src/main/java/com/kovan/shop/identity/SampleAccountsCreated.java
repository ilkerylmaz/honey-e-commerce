package com.kovan.shop.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The sample accounts of a developer's database were created (spec F6 §9). Published inside the creating transaction, so
 * that the sample orders appear together with their customers or not at all. Never published outside the local profile.
 *
 * @param now the time the sample data is relative to
 * @param customers always the same ones in the same order
 */
public record SampleAccountsCreated(UUID adminId, Instant now, List<Customer> customers) {

    public record Customer(UUID userId, UUID addressId) {}
}
