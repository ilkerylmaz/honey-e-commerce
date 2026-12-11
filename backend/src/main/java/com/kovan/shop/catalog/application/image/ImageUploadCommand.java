package com.kovan.shop.catalog.application.image;

import java.util.Objects;
import org.springframework.core.io.InputStreamSource;

/**
 * An uploaded image file. The client's file name and content type are deliberately absent: the type is detected from
 * the bytes and the storage key is generated.
 *
 * @param content can be opened more than once (the header is read first, then the whole file is stored)
 * @param size the exact number of bytes
 * @param altText already trimmed, null if none
 */
public record ImageUploadCommand(InputStreamSource content, long size, String altText) {

    public ImageUploadCommand {
        Objects.requireNonNull(content, "content");
    }
}
