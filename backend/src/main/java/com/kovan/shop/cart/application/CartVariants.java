package com.kovan.shop.cart.application;

import com.kovan.shop.cart.ReservedStock;
import com.kovan.shop.cart.domain.CartLine;
import com.kovan.shop.catalog.CatalogApi;
import com.kovan.shop.catalog.VariantSnapshot;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** The variants of cart lines by id, with the stock that counts for whoever owns the cart. Unknown ids are missing. */
@Component
class CartVariants {

    private final CatalogApi catalog;
    private final ReservedStock reservedStock;

    CartVariants(CatalogApi catalog, ReservedStock reservedStock) {
        this.catalog = catalog;
        this.reservedStock = reservedStock;
    }

    /** With the stock of the catalog. */
    Map<UUID, VariantSnapshot> ofGuest(List<CartLine> lines) {
        return catalog.variants(lines.stream().map(CartLine::variantId).toList()).stream()
                .collect(Collectors.toMap(VariantSnapshot::variantId, Function.identity()));
    }

    /**
     * What the user has reserved counts as stock (spec F4 §5.2). Call with the cart locked.
     *
     * <p>The reservation is read before the stock, and that order matters. A pending order can end between the two
     * reads, which moves its pieces back to the stock (a new one cannot start: checkout waits for the cart). This way
     * round they may count twice, which the next request corrects and checkout catches when it takes the stock. The other
     * way round they would not count at all, and the cart would lose them for good.
     */
    Map<UUID, VariantSnapshot> ofUser(UUID userId, List<CartLine> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Integer> reserved = reservedStock.quantities(userId);
        Map<UUID, VariantSnapshot> variants = ofGuest(lines);
        variants.replaceAll((id, variant) -> variant.plusStock(reserved.getOrDefault(id, 0)));
        return variants;
    }
}
