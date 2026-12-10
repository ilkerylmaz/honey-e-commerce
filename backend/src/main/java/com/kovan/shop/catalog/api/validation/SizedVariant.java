package com.kovan.shop.catalog.api.validation;

/** A variant request with a size, checked by {@link VariantSizeRequired}. */
public interface SizedVariant {

    Integer weightGrams();

    Integer volumeMl();
}
