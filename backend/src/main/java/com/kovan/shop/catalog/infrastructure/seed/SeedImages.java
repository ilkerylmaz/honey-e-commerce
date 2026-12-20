package com.kovan.shop.catalog.infrastructure.seed;

import com.kovan.shop.catalog.application.image.ImageType;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedProduct;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The pictures of a sample product: its photo {@code seed/products/<slug>.webp} (computer generated, 1000 x 1000), or
 * {@link PlaceholderImages} as long as there is none. A product with a photo has no other picture: next to it a
 * placeholder would look broken.
 */
final class SeedImages {

    record SeedImage(byte[] bytes, ImageType type, String altText) {}

    private SeedImages() {}

    /** Cover first; at least one. */
    static List<SeedImage> of(SeedProduct product) {
        List<String> altTexts = product.imageAltTexts();
        byte[] photo = photo(product.slug());
        if (photo != null) {
            return List.of(new SeedImage(photo, ImageType.WEBP, altTexts.getFirst()));
        }
        return IntStream.range(0, altTexts.size())
                .mapToObj(position -> new SeedImage(
                        PlaceholderImages.png(product.categorySlug(), position), ImageType.PNG, altTexts.get(position)))
                .toList();
    }

    /** Null if there is none. */
    private static byte[] photo(String slug) {
        try (InputStream file = SeedImages.class.getResourceAsStream("/seed/products/" + slug + ".webp")) {
            return file == null ? null : file.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the photo of " + slug, ex);
        }
    }
}
