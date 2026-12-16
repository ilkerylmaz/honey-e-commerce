package com.kovan.shop.cart.application;

import com.kovan.shop.cart.infrastructure.CartRepository;
import com.kovan.shop.cart.infrastructure.FavoriteRepository;
import com.kovan.shop.identity.UserDeleted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drops the cart and the favorites of a deleted account (spec F3 §8), in the same transaction as the deletion: both
 * happen or neither. After the commit a crash could lose the event, because there is no event publication registry.
 */
@Component
class AccountDataCleanup {

    private static final Logger log = LoggerFactory.getLogger(AccountDataCleanup.class);

    /** Before the listener of ordering: the cart is locked before the order (spec F4 §5.7). */
    private static final int CART_FIRST = 0;

    private final CartRepository carts;
    private final FavoriteRepository favorites;

    AccountDataCleanup(CartRepository carts, FavoriteRepository favorites) {
        this.carts = carts;
        this.favorites = favorites;
    }

    @EventListener
    @Order(CART_FIRST)
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(UserDeleted event) {
        int deletedCarts = carts.deleteOfUser(event.userId());
        int deletedFavorites = favorites.deleteOfUser(event.userId());
        log.info("Deleted user {}: {} carts and {} favorites removed", event.userId(), deletedCarts, deletedFavorites);
    }
}
