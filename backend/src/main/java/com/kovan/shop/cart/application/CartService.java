package com.kovan.shop.cart.application;

import com.kovan.shop.cart.ShippingApi;
import com.kovan.shop.cart.domain.CartCalculator;
import com.kovan.shop.cart.domain.CartContents;
import com.kovan.shop.cart.domain.CartLine;
import com.kovan.shop.cart.domain.CartMerge;
import com.kovan.shop.cart.domain.CartNotice;
import com.kovan.shop.cart.domain.PricedLine;
import com.kovan.shop.cart.infrastructure.CartRepository;
import com.kovan.shop.cart.infrastructure.CartRepository.CartRow;
import com.kovan.shop.cart.infrastructure.CartRepository.ItemRow;
import com.kovan.shop.catalog.VariantSnapshot;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.IdentityApi;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The guest's cart (preview only) and the account's cart (spec F3 §5). Every answer is calculated from the current
 * catalog. For an account the corrections are stored, so each is reported once; a request that fails changes nothing
 * and so loses no notice.
 *
 * <p>Every request on a stored cart locks the cart row first: concurrent requests of one user run one after the other.
 * Reading costs the same few statements (cart, items, own reservation, variants, shipping settings) whatever the number
 * of lines.
 */
@Service
public class CartService {

    private final CartRepository carts;
    private final CartVariants variants;
    private final ShippingApi shipping;
    private final IdentityApi identity;
    private final CartProperties properties;
    private final Clock clock;

    CartService(
            CartRepository carts,
            CartVariants variants,
            ShippingApi shipping,
            IdentityApi identity,
            CartProperties properties,
            Clock clock) {
        this.carts = carts;
        this.variants = variants;
        this.shipping = shipping;
        this.identity = identity;
        this.properties = properties;
        this.clock = clock;
    }

    /** Calculates a guest cart. Stores nothing. */
    @Transactional(readOnly = true)
    public CartView preview(List<CartLine> lines) {
        return view(CartCalculator.calculate(lines, variants.ofGuest(lines), properties.limits()));
    }

    /** The user's cart; an empty one, without creating it, if there is none. */
    @Transactional
    public CartView get(UUID userId) {
        return stored(userId).map(cart -> settle(userId, cart)).orElseGet(this::empty);
    }

    /**
     * Adds to the quantity of a line, or a new line at the end.
     *
     * @throws DomainException 409 CART_ITEM_UNAVAILABLE, CART_ITEM_OUT_OF_STOCK or CART_LINE_LIMIT_REACHED; 401 or 403 if
     *     the account is deleted or banned, see {@link IdentityApi#lockCustomer}
     */
    @Transactional
    public CartView add(UUID userId, CartLine added) {
        StoredCart cart = storedOrCreated(userId);
        List<CartLine> lines = new ArrayList<>(cart.lines());
        Map<UUID, VariantSnapshot> known = variants.ofUser(userId, concat(lines, List.of(added)));
        VariantSnapshot variant = known.get(added.variantId());
        if (!CartCalculator.isSellable(variant)) {
            throw conflict(ErrorCodes.CART_ITEM_UNAVAILABLE);
        }
        if (variant.stockQuantity() <= 0) {
            throw conflict(ErrorCodes.CART_ITEM_OUT_OF_STOCK);
        }
        int index = cart.indexOf(added.variantId());
        if (index >= 0) {
            lines.set(index, new CartLine(added.variantId(), lines.get(index).quantity() + added.quantity()));
        } else if (CartMerge.countSellable(lines, known) >= properties.maxLines()) {
            throw conflict(ErrorCodes.CART_LINE_LIMIT_REACHED);
        } else {
            lines.add(added);
        }
        return settle(cart, lines, known, List.of());
    }

    /**
     * Sets the quantity of a line.
     *
     * @throws DomainException 404 RESOURCE_NOT_FOUND if the variant is not in the cart
     */
    @Transactional
    public CartView update(UUID userId, CartLine changed) {
        StoredCart cart = stored(userId).orElseThrow(CartService::notFound);
        int index = cart.indexOf(changed.variantId());
        if (index < 0) {
            throw notFound();
        }
        List<CartLine> lines = new ArrayList<>(cart.lines());
        lines.set(index, changed);
        return settle(cart, lines, variants.ofUser(userId, lines), List.of());
    }

    /** Removes a line; fine if there is none. */
    @Transactional
    public CartView remove(UUID userId, UUID variantId) {
        Optional<StoredCart> cart = stored(userId);
        if (cart.isEmpty()) {
            return empty();
        }
        List<CartLine> lines = cart.get().lines().stream()
                .filter(line -> !line.variantId().equals(variantId))
                .toList();
        return settle(cart.get(), lines, variants.ofUser(userId, lines), List.of());
    }

    /**
     * Merges a guest cart (spec §5.2). The same {@code mergeId} twice in a row merges once; the second call answers
     * like {@link #get}.
     *
     * @throws DomainException 401 or 403 if the account is deleted or banned, see {@link IdentityApi#lockCustomer}
     */
    @Transactional
    public CartView merge(UUID userId, UUID mergeId, List<CartLine> guest) {
        StoredCart cart = storedOrCreated(userId);
        if (mergeId.equals(cart.row().lastMergeId())) {
            return settle(userId, cart);
        }
        List<CartLine> lines = cart.lines();
        Map<UUID, VariantSnapshot> known = variants.ofUser(userId, concat(lines, guest));
        CartMerge merge = CartMerge.of(lines, guest, known, properties.limits());
        carts.recordMerge(cart.row().id(), mergeId);
        return settle(cart, merge.lines(), known, merge.notices());
    }

    private CartView settle(UUID userId, StoredCart cart) {
        List<CartLine> lines = cart.lines();
        return settle(cart, lines, variants.ofUser(userId, lines), List.of());
    }

    /**
     * Calculates {@code lines}, stores how the result differs from the stored cart and answers with the result.
     *
     * @param notices reported before those of the calculation
     */
    private CartView settle(
            StoredCart cart, List<CartLine> lines, Map<UUID, VariantSnapshot> known, List<CartNotice> notices) {
        CartContents calculated = CartCalculator.calculate(lines, known, properties.limits());
        store(cart, calculated.lines());
        return view(new CartContents(calculated.lines(), concat(notices, calculated.notices())));
    }

    private void store(StoredCart cart, List<PricedLine> lines) {
        UUID cartId = cart.row().id();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Map<UUID, ItemRow> left =
                cart.items().stream().collect(Collectors.toMap(ItemRow::variantId, Function.identity()));
        // added_at is the order of the lines: it must grow from line to line, also within one request. The database
        // keeps microseconds.
        Instant lastAdded =
                cart.items().isEmpty() ? Instant.EPOCH : cart.items().getLast().addedAt();
        boolean changed = false;
        for (PricedLine line : lines) {
            UUID variantId = line.variant().variantId();
            ItemRow item = left.remove(variantId);
            if (item == null) {
                lastAdded = now.isAfter(lastAdded) ? now : lastAdded.plus(1, ChronoUnit.MICROS);
                carts.insertItem(cartId, variantId, line.quantity(), lastAdded, now);
                changed = true;
            } else if (item.quantity() != line.quantity()) {
                carts.updateQuantity(cartId, variantId, line.quantity(), now);
                changed = true;
            }
        }
        if (!left.isEmpty()) {
            carts.deleteItems(cartId, left.keySet());
            changed = true;
        }
        if (changed) {
            carts.touch(cartId, now);
        }
    }

    /** Locks the cart, then reads its items. */
    private Optional<StoredCart> stored(UUID userId) {
        return carts.lock(userId).map(row -> new StoredCart(row, carts.items(row.id())));
    }

    /**
     * Only for an account that still is one: an access token outlives its account by up to 15 minutes (ADR-0003), and a
     * cart created then would never be deleted. The lock keeps the account, and with it the cart, until the end.
     */
    private StoredCart storedOrCreated(UUID userId) {
        identity.lockCustomer(userId);
        carts.createIfMissing(userId, clock.instant());
        return stored(userId).orElseThrow();
    }

    private record StoredCart(CartRow row, List<ItemRow> items) {

        List<CartLine> lines() {
            return items.stream()
                    .map(item -> new CartLine(item.variantId(), item.quantity()))
                    .toList();
        }

        /** -1 if the variant is not in the cart. */
        int indexOf(UUID variantId) {
            return items.stream().map(ItemRow::variantId).toList().indexOf(variantId);
        }
    }

    private CartView empty() {
        return view(new CartContents(List.of(), List.of()));
    }

    private CartView view(CartContents contents) {
        return new CartView(contents, shipping.quote(contents.subtotal()));
    }

    private static <T> List<T> concat(List<T> first, List<T> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }

    private static DomainException conflict(String code) {
        return new DomainException(code, HttpStatus.CONFLICT);
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }
}
