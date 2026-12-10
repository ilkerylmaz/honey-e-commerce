package com.kovan.shop.catalog.api.admin.dto;

import java.util.Objects;
import org.springframework.web.multipart.MultipartFile;

/**
 * The parts of POST /admin/products/{id}/images. {@code altText} is trimmed like in {@link ImageUpdateRequest}; blank
 * counts as none.
 */
public record ImageUpload(MultipartFile file, String altText) {

    public ImageUpload {
        Objects.requireNonNull(file, "file");
        altText = Texts.stripToNull(altText);
    }
}
