package com.kovan.shop.catalog.api.admin;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** The admin behind a request, for {@code CatalogAdminAction.actorUserId} (spec F2 §8). */
final class AdminActor {

    private AdminActor() {}

    /** The access token's subject is the user id (identity spec F1 §7). */
    static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
