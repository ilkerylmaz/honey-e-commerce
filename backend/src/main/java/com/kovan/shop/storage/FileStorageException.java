package com.kovan.shop.storage;

/** A file could not be stored or deleted. The message names the key, never credentials. */
public class FileStorageException extends RuntimeException {

    public FileStorageException(String message) {
        super(message);
    }

    public FileStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
