package com.kovan.shop.catalog.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.application.image.ImageType;
import com.kovan.shop.catalog.infrastructure.seed.SeedCatalog.SeedProduct;
import com.kovan.shop.catalog.infrastructure.seed.SeedImages.SeedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class SeedImagesTest {

    /** A misspelled file name would otherwise only show as a product that keeps its placeholder. */
    @Test
    void everyPhotoIsTheOnlyPictureOfAProduct() throws IOException {
        Resource[] photos = new PathMatchingResourcePatternResolver().getResources("classpath:/seed/products/*");

        assertThat(photos).isNotEmpty();
        for (Resource photo : photos) {
            String name = photo.getFilename();
            SeedProduct product = SeedCatalog.PRODUCTS.stream()
                    .filter(candidate -> (candidate.slug() + ".webp").equals(name))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("No product for " + name));
            List<SeedImage> images = SeedImages.of(product);
            assertThat(images).as(name).hasSize(1);
            assertThat(images.getFirst().type()).isEqualTo(ImageType.WEBP);
            assertThat(ImageType.detect(Arrays.copyOf(images.getFirst().bytes(), ImageType.HEADER_LENGTH)))
                    .as(name)
                    .contains(ImageType.WEBP);
            assertThat(photo.contentLength()).as(name).isLessThan(250_000);
        }
    }

    @Test
    void aProductWithoutPhotoHasAPlaceholderForEveryAltText() {
        SeedProduct known = SeedCatalog.PRODUCTS.getFirst();
        SeedProduct product = new SeedProduct(
                known.categorySlug(),
                "fotografsiz",
                known.name(),
                known.type(),
                known.originRegion(),
                known.harvestYear(),
                known.featured(),
                known.active(),
                known.shortDescription(),
                known.description(),
                known.storageInfo(),
                known.usageWarnings(),
                List.of("Kavanoz", "Kaşık"),
                known.variants());

        assertThat(SeedImages.of(product))
                .extracting(SeedImage::type, SeedImage::altText)
                .containsExactly(tuple(ImageType.PNG, "Kavanoz"), tuple(ImageType.PNG, "Kaşık"));
    }
}
