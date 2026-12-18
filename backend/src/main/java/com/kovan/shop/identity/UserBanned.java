package com.kovan.shop.identity;

import java.util.UUID;

/**
 * An admin banned an account (spec F5 §5.4): its sessions end and it cannot log in. Published inside the banning
 * transaction; the ordering module listens and cancels the unpaid order in the same transaction. Carries no personal
 * data, the reason neither.
 *
 * @param bannedBy the admin
 */
public record UserBanned(UUID userId, UUID bannedBy) {}
