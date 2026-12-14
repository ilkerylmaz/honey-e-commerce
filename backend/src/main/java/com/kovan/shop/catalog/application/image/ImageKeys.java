package com.kovan.shop.catalog.application.image;

import java.util.UUID;

/**
 * Storage keys of product images (spec F2 §4, §6.1): {@code products/<productId>/<random uuid>.<ext>}. A new key per
 * file, so an existing file is never overwritten, and no uploaded file name ever reaches the key.
 */
public final class ImageKeys {

    private ImageKeys() {}

    public static String newKey(UUID productId, ImageType type) {
        return "products/" + productId + "/" + UUID.randomUUID() + "." + type.extension();
    }
}
