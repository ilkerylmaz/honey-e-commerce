package com.kovan.shop.cart.domain;

import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The cart rules of spec F3 §5.1. Lines that are not on sale disappear, quantities are cut to the limit and to the
 * stock, lines out of stock stay without counting. Calculating the result again gives the same lines and only the
 * OUT_OF_STOCK notices, so whoever stores the result reports each correction once.
 */
public final class CartCalculator {

    private CartCalculator() {}

    /** @param variants the catalog's answer for the variants of {@code lines}, by id; unknown ones are missing */
    public static CartContents calculate(List<CartLine> lines, Map<UUID, VariantSnapshot> variants, CartLimits limits) {
        List<PricedLine> priced = new ArrayList<>();
        List<CartNotice> notices = new ArrayList<>();
        for (CartLine line : lines) {
            VariantSnapshot variant = variants.get(line.variantId());
            if (!isSellable(variant)) {
                notices.add(CartNotice.unavailable(line.variantId(), variant));
                continue;
            }
            boolean inStock = variant.stockQuantity() > 0;
            int quantity = Math.min(line.quantity(), limits.maxQuantityPerLine());
            if (inStock) {
                quantity = Math.min(quantity, variant.stockQuantity());
            }
            if (quantity < line.quantity()) {
                notices.add(CartNotice.quantityReduced(variant, quantity));
            }
            if (!inStock) {
                notices.add(CartNotice.of(CartNoticeCode.OUT_OF_STOCK, variant));
            }
            BigDecimal lineTotal =
                    inStock ? Money.round(variant.price().multiply(BigDecimal.valueOf(quantity))) : Money.ZERO;
            priced.add(new PricedLine(variant, quantity, lineTotal));
        }
        return new CartContents(priced, notices);
    }

    /** Rule 1. Stock does not matter. */
    public static boolean isSellable(VariantSnapshot variant) {
        return variant != null && variant.sellable();
    }
}
