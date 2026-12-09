package com.kovan.shop.identity;

import java.util.UUID;

/**
 * An account was deleted (spec §6.1 "Hesap silme"): the row is anonymised, its addresses, tokens and sessions are gone.
 * Published inside the deletion transaction; later the cart and favourites modules listen to drop their data. Carries
 * no personal data.
 */
public record UserDeleted(UUID userId) {}
