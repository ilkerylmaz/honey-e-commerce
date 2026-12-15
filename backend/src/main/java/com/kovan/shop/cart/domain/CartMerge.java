package com.kovan.shop.cart.domain;

import com.kovan.shop.catalog.VariantSnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Puts a guest cart into the account's cart (spec F3 §5.2): quantities of the same variant are added up, new lines
 * follow in the guest's order while there is room. Stored lines always stay; one that is not on sale any more takes no
 * room, because {@link CartCalculator} removes it next.
 *
 * @param lines still to be calculated: sums may exceed the limit or the stock
 * @param notices the guest lines that were dropped
 */
public record CartMerge(List<CartLine> lines, List<CartNotice> notices) {

    public static CartMerge of(
            List<CartLine> stored, List<CartLine> guest, Map<UUID, VariantSnapshot> variants, CartLimits limits) {
        Map<UUID, CartLine> merged = new LinkedHashMap<>();
        stored.forEach(line -> merged.put(line.variantId(), line));
        List<CartNotice> notices = new ArrayList<>();
        long room = limits.maxLines() - countSellable(stored, variants);
        for (CartLine line : guest) {
            VariantSnapshot variant = variants.get(line.variantId());
            CartLine existing = merged.get(line.variantId());
            if (existing != null) {
                merged.put(line.variantId(), new CartLine(line.variantId(), existing.quantity() + line.quantity()));
            } else if (!CartCalculator.isSellable(variant)) {
                notices.add(CartNotice.unavailable(line.variantId(), variant));
            } else if (room <= 0) {
                notices.add(CartNotice.of(CartNoticeCode.LINE_LIMIT, variant));
            } else {
                merged.put(line.variantId(), line);
                room--;
            }
        }
        return new CartMerge(List.copyOf(merged.values()), List.copyOf(notices));
    }

    /** Lines that count towards the limit of lines. */
    public static long countSellable(List<CartLine> lines, Map<UUID, VariantSnapshot> variants) {
        return lines.stream()
                .filter(line -> CartCalculator.isSellable(variants.get(line.variantId())))
                .count();
    }
}
