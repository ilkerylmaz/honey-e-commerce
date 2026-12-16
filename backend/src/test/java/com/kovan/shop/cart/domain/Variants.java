package com.kovan.shop.cart.domain;

import com.kovan.shop.catalog.ProductType;
import com.kovan.shop.catalog.StockStatus;
import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Catalog answers for the domain tests. */
final class Variants {

    private Variants() {}

    static VariantSnapshot variant(String price, int stock) {
        return variant(price, stock, true);
    }

    static VariantSnapshot notOnSale() {
        return variant("10.00", 10, false);
    }

    private static VariantSnapshot variant(String price, int stock, boolean sellable) {
        return new VariantSnapshot(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "BAL-250",
                ProductType.HONEY,
                "bal",
                "Bal",
                null,
                250,
                null,
                null,
                null,
                new BigDecimal(price),
                1,
                stock,
                5,
                StockStatus.ofVariant(stock, 5),
                sellable);
    }

    static Map<UUID, VariantSnapshot> byId(VariantSnapshot... variants) {
        return Arrays.stream(variants).collect(Collectors.toMap(VariantSnapshot::variantId, Function.identity()));
    }

    static CartLine line(VariantSnapshot variant, int quantity) {
        return new CartLine(variant.variantId(), quantity);
    }
}
