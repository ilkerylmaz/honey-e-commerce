package com.kovan.shop.catalog.image;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/**
 * Test data for the image endpoints: a bare product (the catalog services of 2.3 are not needed), image bytes with the
 * real signatures, and access tokens. The database is shared by the whole test run, so every product is new.
 */
final class ImageFixtures {

    static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    static final byte[] WEBP_SIGNATURE = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    private ImageFixtures() {}

    static byte[] jpeg() {
        return withPayload(JPEG_SIGNATURE, 64);
    }

    static byte[] png() {
        return withPayload(PNG_SIGNATURE, 64);
    }

    static byte[] webp() {
        return withPayload(WEBP_SIGNATURE, 64);
    }

    /** A JPEG of exactly {@code size} bytes. */
    static byte[] jpegOfSize(int size) {
        return withPayload(JPEG_SIGNATURE, size - JPEG_SIGNATURE.length);
    }

    private static byte[] withPayload(byte[] signature, int payload) {
        byte[] bytes = Arrays.copyOf(signature, signature.length + payload);
        Arrays.fill(bytes, signature.length, bytes.length, (byte) 7);
        return bytes;
    }

    /** An inactive product in a new category, without translations or variants: enough for its images. */
    static UUID insertProduct(JdbcClient jdbc) {
        UUID categoryId = jdbc.sql("""
                        INSERT INTO shop.categories (sort_order, is_active, created_at, updated_at)
                        VALUES (0, true, now(), now())
                        RETURNING id
                        """).query(UUID.class).single();
        return jdbc.sql("""
                        INSERT INTO shop.products (category_id, product_type, tax_rate, created_at, updated_at)
                        VALUES (:categoryId, 'HONEY', 1, now(), now())
                        RETURNING id
                        """).param("categoryId", categoryId).query(UUID.class).single();
    }

    static long productVersion(JdbcClient jdbc, UUID productId) {
        return jdbc.sql("SELECT version FROM shop.products WHERE id = :id")
                .param("id", productId)
                .query(Long.class)
                .single();
    }

    /** Ids in sort order, with their positions checked to be 0..n-1. */
    static List<UUID> imageIds(JdbcClient jdbc, UUID productId) {
        List<Integer> orders = jdbc.sql(
                        "SELECT sort_order FROM shop.product_images WHERE product_id = :id ORDER BY sort_order")
                .param("id", productId)
                .query(Integer.class)
                .list();
        for (int i = 0; i < orders.size(); i++) {
            if (orders.get(i) != i) {
                throw new AssertionError("Positions are not dense: " + orders);
            }
        }
        return jdbc.sql("SELECT id FROM shop.product_images WHERE product_id = :id ORDER BY sort_order")
                .param("id", productId)
                .query(UUID.class)
                .list();
    }

    /** An access token as AuthService issues it, with the given permissions; the user need not exist. */
    static String token(JwtEncoder encoder, Clock clock, UUID userId, String... permissions) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("kovan-shop")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of(permissions.length == 0 ? "CUSTOMER" : "ADMIN"))
                .claim("perms", List.of(permissions))
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }
}
