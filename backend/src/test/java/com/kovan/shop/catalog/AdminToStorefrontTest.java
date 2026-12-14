package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.kovan.shop.InMemoryFileStorage;
import com.kovan.shop.common.domain.Permissions;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * Admin writes as the storefront sees them, only through the API (spec F2 §10 criteria 17, 23, 28; PLAN §15 Faz 2
 * "Bitti sayılması için"): a product added with an image and three variants shows on the list, the product page, the
 * category count and the search; reordering images moves the storefront's cover; deactivating the category through the
 * admin API hides the product without touching its own flag (§6.1). Written in 2.8 from the spec.
 */
class AdminToStorefrontTest extends CatalogApiTest {

    private static final byte[] PNG = png();

    @Autowired
    private InMemoryFileStorage files;

    /** Criteria 14, 17 and PLAN §15 Faz 2 (a): image + 3 variants + activation, then visible everywhere. */
    @Test
    void productAddedWithAnImageAndThreeVariantsAppearsOnTheStorefront() {
        String categorySlug = CatalogFixtures.uniqueSlug("kat");
        String categoryId = body(adminPost("/categories", categoryBody(categorySlug, true)))
                .path("id")
                .asString();
        String slug = CatalogFixtures.uniqueSlug("urun");
        String sku = CatalogFixtures.uniqueSku();
        MvcTestResult created = adminPost(
                "/products",
                productBody(
                        UUID.fromString(categoryId),
                        slug,
                        "Kestane Balı",
                        variant(sku + "-1", 250, "GLASS", "349.90", "399.90", 40, 0),
                        variant(sku + "-2", 500, "GLASS", "599.90", null, 3, 1),
                        variant(sku + "-3", 1000, "TIN", "1100.00", null, 0, 2)));
        assertThat(created).hasStatus(201);
        String productId = body(created).path("id").asString();

        MvcTestResult image = upload(productId, "kavanoz.png", "Kestane balı kavanozu");
        assertThat(image).hasStatus(201);
        String imageUrl = body(image).path("url").asString();
        assertThat(imageUrl).startsWith(InMemoryFileStorage.BASE_URL).endsWith(".png");
        assertThat(files.get(imageUrl.substring(InMemoryFileStorage.BASE_URL.length())))
                .hasValueSatisfying(stored -> assertThat(stored.bytes()).isEqualTo(PNG));

        // Not yet on the storefront: new products start inactive.
        assertProblem(get(PRODUCTS + "/" + slug), 404, "RESOURCE_NOT_FOUND");
        assertThat(slugs(getOk(PRODUCTS + "?category=" + categorySlug))).isEmpty();

        assertThat(adminPatch("/products/" + productId + "/active", """
                        {"isActive":true,"version":0}""")).hasStatusOk();

        JsonNode list = getOk(PRODUCTS + "?category=" + categorySlug);
        assertThat(slugs(list)).containsExactly(slug);
        JsonNode summary = list.path("content").get(0);
        assertThat(summary.path("name").asString()).isEqualTo("Kestane Balı");
        assertThat(summary.path("priceFrom").asString()).isEqualTo("349.90");
        assertThat(summary.path("compareAtPriceFrom").asString()).isEqualTo("399.90");
        assertThat(summary.path("hasMultipleVariants").asBoolean()).isTrue();
        assertThat(summary.path("stockStatus").asString()).isEqualTo("IN_STOCK");
        assertThat(summary.path("coverImage").path("url").asString()).isEqualTo(imageUrl);
        assertThat(summary.path("coverImage").path("altText").asString()).isEqualTo("Kestane balı kavanozu");
        assertThat(summary.path("category").path("slug").asString()).isEqualTo(categorySlug);

        JsonNode detail = getOk(PRODUCTS + "/" + slug);
        assertThat(detail.path("variants").findValuesAsString("stockStatus"))
                .containsExactly("IN_STOCK", "LOW_STOCK", "OUT_OF_STOCK");
        assertThat(detail.path("variants").findValuesAsString("price")).containsExactly("349.90", "599.90", "1100.00");
        assertThat(detail.path("variants").get(0).path("compareAtPrice").asString())
                .isEqualTo("399.90");
        assertThat(detail.path("images")).hasSize(1);
        assertThat(detail.path("images").get(0).path("url").asString()).isEqualTo(imageUrl);
        assertThat(detail.findValue("stockQuantity")).isNull();

        // The category counts it, and search finds it, typo included.
        for (JsonNode category : getOk(CATEGORIES)) {
            if (category.path("slug").asString().equals(categorySlug)) {
                assertThat(category.path("productCount").asLong()).isEqualTo(1);
            }
        }
        assertThat(slugs(getOk(PRODUCTS + "?q=kestne&category=" + categorySlug)))
                .containsExactly(slug);
    }

    /** Criterion 23: the new order reaches the list's cover and the product page; deleting the cover moves it on. */
    @Test
    void reorderedImagesMoveTheStorefrontCover() {
        CatalogFixtures.CategoryRow category = fixtures.category();
        CatalogFixtures.ProductRow product =
                fixtures.product(category.id()).variant(250, "GLASS", "100.00").create();
        String productId = product.id().toString();
        String a = id(upload(productId, "a.png", "Birinci"));
        String b = id(upload(productId, "b.png", "İkinci"));
        String c = id(upload(productId, "c.png", "Üçüncü"));
        assertThat(cover(category.slug())).isEqualTo("Birinci");

        assertThat(adminPut("/products/" + productId + "/images/order", """
                        {"imageIds":["%s","%s","%s"]}""".formatted(c, a, b)))
                .hasStatusOk();

        assertThat(cover(category.slug())).isEqualTo("Üçüncü");
        JsonNode detail = getOk(PRODUCTS + "/" + product.slug());
        assertThat(detail.path("images").findValuesAsString("altText")).containsExactly("Üçüncü", "Birinci", "İkinci");
        assertThat(detail.path("coverImage").path("altText").asString()).isEqualTo("Üçüncü");

        assertThat(adminDelete("/images/" + c)).hasStatus(204);

        assertThat(cover(category.slug())).isEqualTo("Birinci");
        assertThat(getOk(PRODUCTS + "/" + product.slug()).path("images").findValuesAsString("altText"))
                .containsExactly("Birinci", "İkinci");
        // An order that leaves an image out changes nothing on the storefront.
        assertThat(adminPut("/products/" + productId + "/images/order", """
                        {"imageIds":["%s"]}""".formatted(b)))
                .hasStatus(400);
        assertThat(cover(category.slug())).isEqualTo("Birinci");
    }

    /** Spec §6.1 "Aktif kategori", through the admin API: the product leaves the storefront, its flag stays. */
    @Test
    void deactivatingTheCategoryHidesItsProductsButKeepsTheirFlag() {
        String categorySlug = CatalogFixtures.uniqueSlug("kat");
        String categoryId = body(adminPost("/categories", categoryBody(categorySlug, true)))
                .path("id")
                .asString();
        String slug = CatalogFixtures.uniqueSlug("urun");
        String productId = body(adminPost(
                        "/products",
                        productBody(
                                UUID.fromString(categoryId),
                                slug,
                                "Bal",
                                variantBody(CatalogFixtures.uniqueSku(), 250, null, "10.00"))))
                .path("id")
                .asString();
        assertThat(adminPatch("/products/" + productId + "/active", """
                        {"isActive":true,"version":0}""")).hasStatusOk();
        assertThat(get(PRODUCTS + "/" + slug)).hasStatusOk();
        String update = """
                {"sortOrder":3,"isActive":%s,"translations":{"tr":{"slug":"%s","name":"Bal"}},"version":%d}""";

        assertThat(adminPut("/categories/" + categoryId, update.formatted(false, categorySlug, 0)))
                .hasStatusOk();

        assertProblem(get(PRODUCTS + "/" + slug), 404, "RESOURCE_NOT_FOUND");
        assertProblem(get(PRODUCTS + "?category=" + categorySlug), 404, "RESOURCE_NOT_FOUND");
        assertThat(body(adminGet("/products/" + productId)).path("isActive").asBoolean())
                .isTrue();

        assertThat(adminPut("/categories/" + categoryId, update.formatted(true, categorySlug, 1)))
                .hasStatusOk();

        assertThat(get(PRODUCTS + "/" + slug)).hasStatusOk();
        assertThat(slugs(getOk(PRODUCTS + "?category=" + categorySlug))).containsExactly(slug);
    }

    // --- helpers ---

    private static String variant(
            String sku,
            int weightGrams,
            String packaging,
            String price,
            String compareAtPrice,
            int stock,
            int sortOrder) {
        return """
                {"sku":"%s","weightGrams":%d,"packaging":"%s","price":"%s","compareAtPrice":%s,"stockQuantity":%d,\
                "lowStockThreshold":5,"sortOrder":%d}""".formatted(
                        sku,
                        weightGrams,
                        packaging,
                        price,
                        compareAtPrice == null ? "null" : "\"" + compareAtPrice + "\"",
                        stock,
                        sortOrder);
    }

    private MvcTestResult upload(String productId, String fileName, String altText) {
        return mvc.post()
                .uri(ADMIN + "/products/" + productId + "/images")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(adminId, Permissions.CATALOG_WRITE))
                .multipart()
                .file(new MockMultipartFile("file", fileName, MediaType.IMAGE_PNG_VALUE, PNG))
                .file(new MockMultipartFile(
                        "altText", "", MediaType.TEXT_PLAIN_VALUE, altText.getBytes(StandardCharsets.UTF_8)))
                .exchange();
    }

    private String id(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return body(result).path("id").asString();
    }

    /** The cover's alt text of the only product in the category, as the list shows it. */
    private String cover(String categorySlug) {
        List<String> covers = new ArrayList<>();
        getOk(PRODUCTS + "?category=" + categorySlug)
                .path("content")
                .forEach(item ->
                        covers.add(item.path("coverImage").path("altText").asString()));
        assertThat(covers).hasSize(1);
        return covers.getFirst();
    }

    /** A real 2x2 PNG, encoded by ImageIO (the type comes from the first bytes, spec §6.1). */
    private static byte[] png() {
        BufferedImage picture = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        picture.setRGB(0, 0, 0xE8A317);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(picture, "png", out)) {
                throw new IllegalStateException("No PNG writer");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }
}
