package com.kovan.shop.storage.infrastructure;

import com.kovan.shop.storage.FileStorageException;
import java.util.regex.Pattern;

/**
 * The keys the adapters accept: exactly the catalog's layout {@code products/<uuid>/<uuid>.<jpg|png|webp>} (spec F2
 * §6.1), with lower-case hex UUIDs. No other dot, no empty segment, no leading slash, no percent sign or backslash, no
 * device name: a key can never climb out of its folder or change the meaning of a URL it is put into.
 */
final class StorageKeys {

    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private static final Pattern KEY = Pattern.compile("products/" + UUID + "/" + UUID + "\\.(jpg|png|webp)");

    private StorageKeys() {}

    static boolean isValid(String key) {
        return key != null && KEY.matcher(key).matches();
    }

    /** @throws FileStorageException if the key is not {@linkplain #isValid valid} */
    static String require(String key) {
        if (!isValid(key)) {
            // The key itself may be hostile; it is not echoed.
            throw new FileStorageException("Invalid storage key");
        }
        return key;
    }
}
