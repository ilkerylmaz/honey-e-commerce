package com.kovan.shop.cart.domain;

import com.kovan.shop.catalog.VariantSnapshot;
import java.util.UUID;

/**
 * @param productName null if the variant is unknown
 * @param quantity the new quantity, only for QUANTITY_REDUCED
 */
public record CartNotice(CartNoticeCode code, UUID variantId, String productName, Integer quantity) {

    static CartNotice of(CartNoticeCode code, VariantSnapshot variant) {
        return new CartNotice(code, variant.variantId(), variant.productName(), null);
    }

    static CartNotice quantityReduced(VariantSnapshot variant, int quantity) {
        return new CartNotice(CartNoticeCode.QUANTITY_REDUCED, variant.variantId(), variant.productName(), quantity);
    }

    /** @param variant null if the catalog does not know the id */
    static CartNotice unavailable(UUID variantId, VariantSnapshot variant) {
        return new CartNotice(
                CartNoticeCode.UNAVAILABLE, variantId, variant == null ? null : variant.productName(), null);
    }
}
