package com.kovan.shop.cart.application;

import com.kovan.shop.cart.infrastructure.FavoriteRepository;
import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.catalog.ProductCard;
import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.IdentityApi;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The favorite products of an account (spec F3 §3 "Favoriler"). A product that is not on sale stays a favorite but is
 * not listed, and comes back when it is on sale again.
 */
@Service
public class FavoriteService {

    public static final int MAX_FAVORITES = 200;

    private final FavoriteRepository favorites;
    private final CatalogApi catalog;
    private final IdentityApi identity;
    private final Clock clock;

    FavoriteService(FavoriteRepository favorites, CatalogApi catalog, IdentityApi identity, Clock clock) {
        this.favorites = favorites;
        this.catalog = catalog;
        this.identity = identity;
        this.clock = clock;
    }

    /**
     * Newest first. Only the catalog knows which favorites are on sale, so it is asked for all of them (at most
     * {@value #MAX_FAVORITES}, one statement) and the page is cut here; that keeps the total right.
     */
    @Transactional(readOnly = true)
    public Page<ProductCard> list(UUID userId, int page, int size) {
        List<UUID> productIds = favorites.productIds(userId);
        Map<UUID, ProductCard> cards = catalog.productCards(productIds).stream()
                .collect(Collectors.toMap(ProductCard::id, Function.identity()));
        List<ProductCard> listed =
                productIds.stream().map(cards::get).filter(Objects::nonNull).toList();
        PageRequest request = PageRequest.of(page, size);
        List<ProductCard> content =
                listed.stream().skip(request.getOffset()).limit(size).toList();
        return new PageImpl<>(content, request, listed.size());
    }

    /** All favorites, also those that are not on sale. Newest first. */
    @Transactional(readOnly = true)
    public List<UUID> productIds(UUID userId) {
        return favorites.productIds(userId);
    }

    /**
     * Fine if it is a favorite already.
     *
     * @throws DomainException 404 RESOURCE_NOT_FOUND for a product that is not on sale, 409 FAVORITE_LIMIT_REACHED; 401 or
     *     403 if the account is deleted or banned, see {@link IdentityApi#lockCustomer}
     */
    @Transactional
    public void add(UUID userId, UUID productId) {
        // An access token outlives its account; what it adds then would never be deleted (as in CartService).
        identity.lockCustomer(userId);
        favorites.lockAdditions(userId);
        List<UUID> productIds = favorites.productIds(userId);
        if (productIds.contains(productId)) {
            return;
        }
        if (!catalog.isSellableProduct(productId)) {
            throw new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
        if (productIds.size() >= MAX_FAVORITES) {
            throw new DomainException(ErrorCodes.FAVORITE_LIMIT_REACHED, HttpStatus.CONFLICT);
        }
        favorites.insert(userId, productId, clock.instant());
    }

    /** Fine if it is none. */
    @Transactional
    public void remove(UUID userId, UUID productId) {
        favorites.delete(userId, productId);
    }
}
