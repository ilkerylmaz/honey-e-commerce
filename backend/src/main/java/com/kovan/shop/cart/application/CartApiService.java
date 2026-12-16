package com.kovan.shop.cart.application;

import com.kovan.shop.cart.CartApi;
import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.cart.domain.CartCalculator;
import com.kovan.shop.cart.domain.CartLine;
import com.kovan.shop.cart.domain.PricedLine;
import com.kovan.shop.cart.infrastructure.CartRepository;
import com.kovan.shop.cart.infrastructure.CartRepository.CartRow;
import com.kovan.shop.cart.infrastructure.CartRepository.ItemRow;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@link CartApi}, by the same rules as the cart the customer sees ({@link CartService}). */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class CartApiService implements CartApi {

    private final CartRepository carts;
    private final CartVariants variants;
    private final CartProperties properties;
    private final Clock clock;

    CartApiService(CartRepository carts, CartVariants variants, CartProperties properties, Clock clock) {
        this.carts = carts;
        this.variants = variants;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void lock(UUID userId) {
        carts.lock(userId);
    }

    @Override
    public List<PurchasableLine> purchasableLines(UUID userId) {
        Optional<CartRow> cart = carts.lock(userId);
        if (cart.isEmpty()) {
            return List.of();
        }
        List<CartLine> lines = carts.items(cart.get().id()).stream()
                .map(item -> new CartLine(item.variantId(), item.quantity()))
                .toList();
        return CartCalculator.calculate(lines, variants.ofUser(userId, lines), properties.limits()).lines().stream()
                .filter(PricedLine::inStock)
                .map(line -> new PurchasableLine(line.variant(), line.quantity(), line.lineTotal()))
                .toList();
    }

    @Override
    public void removeOrdered(UUID userId, Map<UUID, Integer> quantities) {
        Optional<CartRow> cart = carts.lock(userId);
        if (cart.isEmpty()) {
            return;
        }
        UUID cartId = cart.get().id();
        Instant now = clock.instant();
        List<UUID> finished = new ArrayList<>();
        boolean changed = false;
        for (ItemRow item : carts.items(cartId)) {
            int ordered = quantities.getOrDefault(item.variantId(), 0);
            if (ordered <= 0) {
                continue;
            }
            changed = true;
            int left = item.quantity() - ordered;
            if (left > 0) {
                carts.updateQuantity(cartId, item.variantId(), left, now);
            } else {
                finished.add(item.variantId());
            }
        }
        if (!finished.isEmpty()) {
            carts.deleteItems(cartId, finished);
        }
        if (changed) {
            carts.touch(cartId, now);
        }
    }
}
