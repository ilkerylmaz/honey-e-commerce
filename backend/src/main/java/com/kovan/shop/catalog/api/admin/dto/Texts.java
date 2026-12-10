package com.kovan.shop.catalog.api.admin.dto;

/** Trimming of request texts before validation. */
final class Texts {

    private Texts() {}

    static String strip(String value) {
        return value == null ? null : value.strip();
    }

    /** Optional texts: blank counts as none. */
    static String stripToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
