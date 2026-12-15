package com.kovan.shop.cart.api;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** Whose cart and favorites a request is about: always the caller's own. */
final class Customer {

    private Customer() {}

    /** The access token's subject is the user id (identity spec F1 §7). */
    static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
