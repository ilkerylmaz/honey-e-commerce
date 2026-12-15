package com.kovan.shop.identity;

import java.util.UUID;

/**
 * An account was deleted (spec §6.1 "Hesap silme"): the row is anonymised, its addresses, tokens and sessions are gone.
 * Published inside the deletion transaction; the cart module listens and drops the cart and the favorites in the same
 * transaction. Carries no personal data.
 */
public record UserDeleted(UUID userId) {}
