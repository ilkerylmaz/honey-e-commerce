package com.kovan.shop.ordering.domain;

import java.util.UUID;

/** Stock an unpaid order holds. */
public record ReservedPieces(UUID variantId, int quantity) {}
