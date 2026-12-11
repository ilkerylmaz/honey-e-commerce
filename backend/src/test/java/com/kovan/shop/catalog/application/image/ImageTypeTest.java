package com.kovan.shop.catalog.application.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Spec F2 §6.1: the type comes from the first bytes only. */
class ImageTypeTest {

    @Test
    void recognizesTheThreeSignatures() {
        assertThat(ImageType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xDB}))
                .contains(ImageType.JPEG);
        assertThat(ImageType.detect(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}))
                .contains(ImageType.PNG);
        assertThat(ImageType.detect(new byte[] {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P'}))
                .contains(ImageType.WEBP);
    }

    @Test
    void extensionsAndMediaTypes() {
        assertThat(ImageType.JPEG.extension()).isEqualTo("jpg");
        assertThat(ImageType.JPEG.mediaType()).isEqualTo("image/jpeg");
        assertThat(ImageType.PNG.extension()).isEqualTo("png");
        assertThat(ImageType.WEBP.mediaType()).isEqualTo("image/webp");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "%PDF-1.7",
                "<!DOCTYPE html><html>",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>",
                "<?xml version=\"1.0\"?><svg/>",
                "GIF89a",
                "BM",
                "RIFF\u0000\u0000\u0000\u0000WAVE",
                ""
            })
    void rejectsEverythingElse(String content) {
        assertThat(ImageType.detect(content.getBytes(StandardCharsets.ISO_8859_1)))
                .isEmpty();
    }

    @Test
    void truncatedSignaturesAreRejected() {
        assertThat(ImageType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8})).isEmpty();
        assertThat(ImageType.detect(new byte[] {(byte) 0x89, 'P', 'N', 'G'})).isEmpty();
        assertThat(ImageType.detect(new byte[] {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B'}))
                .isEmpty();
    }
}
