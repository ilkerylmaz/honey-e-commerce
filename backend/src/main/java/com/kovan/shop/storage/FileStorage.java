package com.kovan.shop.storage;

import java.io.InputStream;

/**
 * Port for storing public files such as product images (PLAN §5.2, spec F2 §6.1). Adapters: local disk for development,
 * Supabase Storage for production. The caller owns the key layout, e.g. {@code products/{productId}/{uuid}.webp}; keys
 * never contain a user-supplied file name.
 */
public interface FileStorage {

    /**
     * Stores {@code content} under {@code key}. The caller generates a new key for each file, so an existing file is
     * never meant to be overwritten.
     *
     * @param contentLength the exact number of bytes in {@code content}
     * @param contentType the type detected by the caller from the file's bytes, never the client's claim
     * @throws FileStorageException if the file could not be stored
     */
    void put(String key, InputStream content, long contentLength, String contentType);

    /**
     * Deletes the file under {@code key}. A key with no file is not an error.
     *
     * @throws FileStorageException if the file could not be deleted
     */
    void delete(String key);

    /** An absolute URL under which a browser can load the file directly. Computed, so it needs no I/O. */
    String publicUrl(String key);
}
