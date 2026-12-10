package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.domain.ProductImage;
import com.kovan.shop.storage.FileStorage;
import java.util.UUID;

/**
 * A product image as the services return it: the storage key already turned into a browser URL by the
 * {@link FileStorage} adapter (spec F2 §6.1). The api layer maps it to its response records.
 *
 * @param sortOrder 0 is the cover
 */
public record ImageView(UUID id, String url, String altText, int sortOrder) {

    public static ImageView of(ProductImage image, FileStorage storage) {
        return new ImageView(
                image.getId(), storage.publicUrl(image.getStorageKey()), image.getAltText(), image.getSortOrder());
    }
}
