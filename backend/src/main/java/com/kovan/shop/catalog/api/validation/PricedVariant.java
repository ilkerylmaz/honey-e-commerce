package com.kovan.shop.catalog.api.validation;

import java.math.BigDecimal;

/** A variant request with a price, checked by {@link CompareAtPriceGreater}. */
public interface PricedVariant {

    BigDecimal price();

    BigDecimal compareAtPrice();
}
