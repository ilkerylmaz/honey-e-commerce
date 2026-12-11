package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.domain.ProductImage;
import com.kovan.shop.storage.FileStorage;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Turns stored images into {@link ImageView}s with browser URLs. The {@link FileStorage} adapter is looked up when an
 * image is mapped, not at startup: the application must start (and serve products without images) in a configuration
 * that has no storage adapter yet.
 */
@Component
class ImageUrls {

    private final ObjectProvider<FileStorage> storage;

    ImageUrls(ObjectProvider<FileStorage> storage) {
        this.storage = storage;
    }

    ImageView view(UUID id, String storageKey, String altText, int sortOrder) {
        return new ImageView(id, storage.getObject().publicUrl(storageKey), altText, sortOrder);
    }

    ImageView view(ProductImage image) {
        return ImageView.of(image, storage.getObject());
    }
}
