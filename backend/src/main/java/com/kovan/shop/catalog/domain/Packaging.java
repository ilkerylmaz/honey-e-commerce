package com.kovan.shop.catalog.domain;

/** Packaging of a variant (spec §3, product_variants_packaging_ck). Optional on a variant. Stored by name. */
public enum Packaging {
    GLASS,
    TIN,
    PLASTIC,
    /** Honeycomb. */
    COMB,
    OTHER
}
