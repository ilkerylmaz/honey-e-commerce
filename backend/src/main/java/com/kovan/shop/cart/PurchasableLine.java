package com.kovan.shop.cart;

import com.kovan.shop.catalog.VariantSnapshot;
import java.math.BigDecimal;

/**
 * A cart line that can be ordered as it is.
 *
 * @param variant its stock includes what the customer has reserved already, so it is not what the catalog has left
 * @param quantity at least 1, within the limit per line and the stock
 * @param lineTotal price times quantity, VAT included
 */
public record PurchasableLine(VariantSnapshot variant, int quantity, BigDecimal lineTotal) {}
