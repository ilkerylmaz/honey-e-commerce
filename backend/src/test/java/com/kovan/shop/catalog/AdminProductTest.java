package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import com.kovan.shop.catalog.CatalogFixtures.CategoryRow;
import com.kovan.shop.catalog.CatalogFixtures.Variant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * Product management (spec F2 §6, §6.1, §6.2; acceptance criteria 14, 17–20, 25): creation with variants, activation,
 * updates with versions, slugs, the admin list and its filters, validation, events.
 */
@RecordApplicationEvents
class AdminProductTest extends CatalogApiTest {

    @Autowired
    private ApplicationEvents events;

    private JsonNode create(UUID categoryId, String slug, String name, String... variants) {
        MvcTestResult created = adminPost("/products", productBody(categoryId, slug, name, variants));
        assertThat(created).hasStatus(201);
        return body(created);
    }

    private static String updateBody(UUID categoryId, String slug, String name, long version) {
        return """
                {"categoryId":"%s","productType":"POLLEN","taxRate":10,"originRegion":"Ege","harvestYear":2024,\
                "isFeatured":true,"translations":{"tr":{"slug":"%s","name":"%s","usageWarnings":"Alerji uyarısı"}},\
                "version":%d}""".formatted(categoryId, slug, name, version);
    }

    /** Criterion 17 without the image (2.4 covers uploads): created inactive, visible once activated. */
    @Test
    void createdProductIsInactiveUntilActivated() {
        String categorySlug = CatalogFixtures.uniqueSlug("kat");
        UUID categoryId = UUID.fromString(body(adminPost("/categories", categoryBody(categorySlug, true)))
                .path("id")
                .asString());
        String slug = CatalogFixtures.uniqueSlug("urun");
        String sku = CatalogFixtures.uniqueSku();
        MvcTestResult created = adminPost(
                "/products",
                productBody(
                        categoryId,
                        slug,
                        "Kestane Balı",
                        variantBody(sku + "-1", 1000, "TIN", "900"),
                        variantBody(sku + "-2", 250, "GLASS", "349.9"),
                        variantBody(sku + "-3", 500, "GLASS", "599.90")));

        assertThat(created).hasStatus(201);
        JsonNode product = body(created);
        String id = product.path("id").asString();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(ADMIN + "/products/" + id);
        assertThat(product.path("isActive").asBoolean()).isFalse();
        assertThat(product.path("isFeatured").asBoolean()).isFalse();
        assertThat(product.path("version").asLong()).isZero();
        assertThat(product.path("taxRate").asInt()).isEqualTo(1);
        assertThat(product.path("categoryId").asString()).isEqualTo(categoryId.toString());
        assertThat(product.path("translations").path("tr").path("name").asString())
                .isEqualTo("Kestane Balı");
        assertThat(product.path("variants")).hasSize(3);
        JsonNode variant = product.path("variants").get(0);
        assertThat(variant.path("stockQuantity").asInt()).isEqualTo(10);
        assertThat(variant.path("lowStockThreshold").asInt()).isEqualTo(3);
        assertThat(variant.path("isActive").asBoolean()).isTrue();
        assertThat(product.path("variants").findValuesAsString("price")).contains("349.90", "599.90", "900.00");
        assertThat(product.path("images")).isEmpty();
        assertProblem(get(PRODUCTS + "/" + slug), 404, "RESOURCE_NOT_FOUND");
        assertThat(body(adminGet("/products/" + id))).isEqualTo(product);

        MvcTestResult activated = adminPatch("/products/" + id + "/active", """
                {"isActive":true,"version":0}""");

        assertThat(activated).hasStatusOk();
        assertThat(body(activated).path("isActive").asBoolean()).isTrue();
        assertThat(body(activated).path("version").asLong()).isEqualTo(1);
        JsonNode page = getOk(PRODUCTS + "/" + slug);
        assertThat(page.path("priceFrom").asString()).isEqualTo("349.90");
        assertThat(page.path("variants")).hasSize(3);
        assertThat(page.path("variants").get(0).has("stockQuantity")).isFalse();
        assertThat(slugs(getOk(PRODUCTS + "?category=" + categorySlug))).containsExactly(slug);

        List<CatalogAdminAction> actions = actions();
        assertThat(actions)
                .extracting(CatalogAdminAction::action)
                .containsExactly(
                        Action.CATEGORY_CREATED,
                        Action.PRODUCT_CREATED,
                        Action.VARIANT_CREATED,
                        Action.VARIANT_CREATED,
                        Action.VARIANT_CREATED,
                        Action.PRODUCT_ACTIVATED);
        CatalogAdminAction productCreated = actions.get(1);
        assertThat(productCreated.entityType()).isEqualTo(EntityType.PRODUCT);
        assertThat(productCreated.entityId()).isEqualTo(UUID.fromString(id));
        assertThat(productCreated.after())
                .containsEntry("slug", slug)
                .containsEntry("productType", "HONEY")
                .containsEntry("isActive", false);
        assertThat(actions.get(2).entityType()).isEqualTo(EntityType.VARIANT);
        assertThat(actions.get(2).after()).containsEntry("productId", id);
        assertThat(actions.getLast().before()).containsEntry("isActive", false);
        assertThat(actions.getLast().after()).containsEntry("isActive", true);
    }

    /** Criterion 18. */
    @Test
    void productWithoutActiveVariantCannotBeActivated() {
        UUID categoryId = createCategory();
        JsonNode bare = create(categoryId, CatalogFixtures.uniqueSlug("urun"), "Bal");
        String id = bare.path("id").asString();

        assertProblem(adminPatch("/products/" + id + "/active", """
                {"isActive":true,"version":0}"""), 409, "PRODUCT_NO_ACTIVE_VARIANT");

        // With only an inactive variant it is still refused.
        JsonNode variant = body(adminPost(
                "/products/" + id + "/variants", variantBody(CatalogFixtures.uniqueSku(), 250, null, "10.00")));
        assertThat(adminPut("/variants/" + variant.path("id").asString(), """
                {"sku":"%s","weightGrams":250,"price":"10.00","lowStockThreshold":5,"sortOrder":0,"isActive":false,\
                "version":0}""".formatted(
                                variant.path("sku").asString())))
                .hasStatusOk();
        assertProblem(adminPatch("/products/" + id + "/active", """
                {"isActive":true,"version":0}"""), 409, "PRODUCT_NO_ACTIVE_VARIANT");
        // Deactivating an inactive product changes nothing.
        assertThat(adminPatch("/products/" + id + "/active", """
                {"isActive":false,"version":0}""")).hasStatusOk();
        assertThat(actions())
                .extracting(CatalogAdminAction::action)
                .doesNotContain(Action.PRODUCT_ACTIVATED, Action.PRODUCT_DEACTIVATED);
    }

    @Test
    void activationNeedsTheCurrentVersionAndCanBeUndone() {
        UUID categoryId = createCategory();
        String id = create(
                        categoryId,
                        CatalogFixtures.uniqueSlug("urun"),
                        "Bal",
                        variantBody(CatalogFixtures.uniqueSku(), 250, null, "10.00"))
                .path("id")
                .asString();

        assertProblem(adminPatch("/products/" + id + "/active", """
                {"isActive":true,"version":7}"""), 409, "CONCURRENT_MODIFICATION");
        assertThat(adminPatch("/products/" + id + "/active", """
                {"isActive":true,"version":0}""")).hasStatusOk();
        MvcTestResult deactivated = adminPatch("/products/" + id + "/active", """
                {"isActive":false,"version":1}""");

        assertThat(deactivated).hasStatusOk();
        assertThat(body(deactivated).path("isActive").asBoolean()).isFalse();
        assertThat(actions()).extracting(CatalogAdminAction::action).endsWith(Action.PRODUCT_DEACTIVATED);
        assertProblem(adminPatch("/products/" + UUID.randomUUID() + "/active", """
                        {"isActive":true,"version":0}"""), 404, "RESOURCE_NOT_FOUND");
    }

    /** Criterion 20. */
    @Test
    void updateChangesFieldsAndTextsWithTheCurrentVersion() {
        UUID categoryId = createCategory();
        UUID otherCategoryId = createCategory();
        String slug = CatalogFixtures.uniqueSlug("urun");
        String id = create(categoryId, slug, "Bal").path("id").asString();
        String newSlug = CatalogFixtures.uniqueSlug("urun");

        MvcTestResult updated = adminPut("/products/" + id, updateBody(otherCategoryId, newSlug, "Polen", 0));

        assertThat(updated).hasStatusOk();
        JsonNode product = body(updated);
        assertThat(product.path("version").asLong()).isEqualTo(1);
        assertThat(product.path("categoryId").asString()).isEqualTo(otherCategoryId.toString());
        assertThat(product.path("productType").asString()).isEqualTo("POLLEN");
        assertThat(product.path("taxRate").asInt()).isEqualTo(10);
        assertThat(product.path("isFeatured").asBoolean()).isTrue();
        assertThat(product.path("translations").path("tr").path("slug").asString())
                .isEqualTo(newSlug);
        assertThat(product.path("translations").path("tr").path("usageWarnings").asString())
                .isEqualTo("Alerji uyarısı");
        assertThat(product.path("translations").path("tr").path("description").isNull())
                .isTrue();

        // A second admin with the version it read gets a conflict.
        assertProblem(
                adminPut("/products/" + id, updateBody(otherCategoryId, newSlug, "Başka", 0)),
                409,
                "CONCURRENT_MODIFICATION");
        assertThat(adminPut("/products/" + id, updateBody(otherCategoryId, newSlug, "Polen", 1)))
                .hasStatusOk();

        CatalogAdminAction update = actions().stream()
                .filter(action -> action.action() == Action.PRODUCT_UPDATED)
                .findFirst()
                .orElseThrow();
        assertThat(update.before())
                .containsEntry("slug", slug)
                .containsEntry("productType", "HONEY")
                .containsEntry("categoryId", categoryId.toString());
        assertThat(update.after())
                .containsEntry("slug", newSlug)
                .containsEntry("taxRate", 10)
                .containsEntry("isFeatured", true)
                .containsEntry("harvestYear", 2024);
    }

    @Test
    void unknownCategoryIsAFieldError() {
        assertFieldErrors(
                adminPost("/products", productBody(UUID.randomUUID(), CatalogFixtures.uniqueSlug("urun"), "Bal")),
                tuple("categoryId", "CATEGORY_NOT_FOUND"));
        String id = create(createCategory(), CatalogFixtures.uniqueSlug("urun"), "Bal")
                .path("id")
                .asString();
        assertFieldErrors(
                adminPut("/products/" + id, updateBody(UUID.randomUUID(), CatalogFixtures.uniqueSlug("u"), "Bal", 0)),
                tuple("categoryId", "CATEGORY_NOT_FOUND"));
        assertProblem(adminGet("/products/" + UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
        assertProblem(
                adminPut("/products/" + UUID.randomUUID(), updateBody(UUID.randomUUID(), "x", "Bal", 0)),
                404,
                "RESOURCE_NOT_FOUND");
    }

    /** Criterion 19 (the race: CatalogRaceTest). */
    @Test
    void slugsAndSkusAreUnique() {
        UUID categoryId = createCategory();
        String slug = CatalogFixtures.uniqueSlug("urun");
        String sku = CatalogFixtures.uniqueSku();
        String id = create(categoryId, slug, "Bal", variantBody(sku, 250, null, "10.00"))
                .path("id")
                .asString();

        assertProblem(adminPost("/products", productBody(categoryId, slug, "Bal")), 409, "PRODUCT_SLUG_TAKEN");
        assertProblem(adminPost("/products", productBody(categoryId, "filters", "Bal")), 409, "PRODUCT_SLUG_TAKEN");
        assertProblem(
                adminPost(
                        "/products",
                        productBody(
                                categoryId,
                                CatalogFixtures.uniqueSlug("urun"),
                                "Bal",
                                variantBody(sku, 500, null, "1"))),
                409,
                "SKU_TAKEN");
        String newSku = CatalogFixtures.uniqueSku();
        assertProblem(
                adminPost(
                        "/products",
                        productBody(
                                categoryId,
                                CatalogFixtures.uniqueSlug("urun"),
                                "Bal",
                                variantBody(newSku, 250, null, "1"),
                                variantBody(newSku, 500, null, "1"))),
                409,
                "SKU_TAKEN");
        assertProblem(
                adminPost(
                        "/products",
                        productBody(
                                categoryId,
                                CatalogFixtures.uniqueSlug("urun"),
                                "Bal",
                                variantBody(CatalogFixtures.uniqueSku(), 250, "GLASS", "1"),
                                variantBody(CatalogFixtures.uniqueSku(), 250, "GLASS", "2"))),
                409,
                "VARIANT_DUPLICATE");
        String otherId = create(categoryId, CatalogFixtures.uniqueSlug("urun"), "Bal")
                .path("id")
                .asString();
        assertProblem(
                adminPut("/products/" + otherId, updateBody(categoryId, slug, "Bal", 0)), 409, "PRODUCT_SLUG_TAKEN");
        assertProblem(
                adminPut("/products/" + otherId, updateBody(categoryId, "filters", "Bal", 0)),
                409,
                "PRODUCT_SLUG_TAKEN");
        // Its own slug is not "taken".
        assertThat(adminPut("/products/" + id, updateBody(categoryId, slug, "Bal", 0)))
                .hasStatusOk();
        // Nothing of the refused requests was written.
        assertThat(jdbc.sql("SELECT count(*) FROM shop.product_variants WHERE sku = :sku")
                        .param("sku", newSku)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void adminListFindsByNameOrSkuAndFiltersByStatus() {
        CategoryRow category = fixtures.category();
        String token = "Zq" + UUID.randomUUID().toString().substring(0, 8);
        String sku = CatalogFixtures.uniqueSku();
        var active = fixtures.product(category.id())
                .name("Çiçek Balı " + token)
                .createdAt(Instant.now().minusSeconds(10))
                .variant(new Variant(250, null, null, "10.00", null, 4, 5, true, 0))
                .variant(new Variant(500, null, null, "18.00", null, 0, 5, true, 1))
                .variant(new Variant(1000, null, null, "30.00", null, 50, 5, false, 2))
                .images(1)
                .create();
        var inactive = fixtures.product(category.id())
                .name("Kestane Balı " + token)
                .active(false)
                .variant(new Variant(250, null, null, "10.00", null, 0, 5, true, 0))
                .create();
        jdbc.sql("UPDATE shop.product_variants SET sku = :sku WHERE id = :id")
                .param("sku", sku)
                .param("id", inactive.variantIds().getFirst())
                .update();
        String byCategory = "&category=" + category.id();

        JsonNode all = body(adminGet("/products?q=" + token.toLowerCase()));
        assertThat(slugs(all)).containsExactly(inactive.slug(), active.slug());
        JsonNode row = all.path("content").get(1);
        assertThat(row.path("name").asString()).isEqualTo("Çiçek Balı " + token);
        assertThat(row.path("categoryId").asString()).isEqualTo(category.id().toString());
        assertThat(row.path("categoryName").asString()).isEqualTo("Kategori");
        assertThat(row.path("isActive").asBoolean()).isTrue();
        assertThat(row.path("variantCount").asInt()).isEqualTo(3);
        assertThat(row.path("totalStock").asLong()).isEqualTo(4);
        assertThat(row.path("outOfStockVariantCount").asInt()).isEqualTo(1);
        assertThat(row.path("coverImage").path("url").asString()).isNotBlank();
        assertThat(row.path("version").asLong()).isZero();
        assertThat(all.path("page").path("size").asInt()).isEqualTo(20);

        // Accent and case folded name, or part of a SKU.
        assertThat(slugs(body(adminGet("/products?q=cicek%20bali%20" + token + byCategory))))
                .containsExactly(active.slug());
        assertThat(slugs(body(adminGet("/products?q=" + sku.substring(2, 14).toLowerCase()))))
                .containsExactly(inactive.slug());
        // LIKE wildcards in the input are literal.
        assertThat(slugs(body(adminGet("/products?q=%25" + byCategory)))).isEmpty();
        assertThat(slugs(body(adminGet("/products?q=_" + byCategory)))).isEmpty();

        assertThat(slugs(body(adminGet("/products?status=active" + byCategory))))
                .containsExactly(active.slug());
        assertThat(slugs(body(adminGet("/products?status=inactive" + byCategory))))
                .containsExactly(inactive.slug());
        assertThat(slugs(body(adminGet("/products?status=out_of_stock" + byCategory))))
                .containsExactly(inactive.slug());
        assertThat(slugs(body(adminGet("/products?status=all&size=1&page=1" + byCategory))))
                .containsExactly(active.slug());
        assertProblem(adminGet("/products?status=deleted"), 400, "VALIDATION_FAILED");
        assertFieldErrors(adminGet("/products?size=101"), tuple("size", "Max"));
    }

    static Stream<Arguments> invalidProducts() {
        String ok = "{\"slug\":\"bal\",\"name\":\"Bal\"}";
        String variant = "{\"sku\":\"BAL-1\",\"weightGrams\":250,\"price\":\"10.00\"}";
        return Stream.of(
                invalid(
                        "name blank",
                        ok.replace("\"Bal\"", "\" \""),
                        variant,
                        tuple("translations[tr].name", "NotBlank")),
                invalid(
                        "name too long",
                        ok.replace("\"Bal\"", "\"" + "a".repeat(201) + "\""),
                        variant,
                        tuple("translations[tr].name", "Size")),
                invalid(
                        "short description too long",
                        ok.replace("}", ",\"shortDescription\":\"" + "a".repeat(301) + "\"}"),
                        variant,
                        tuple("translations[tr].shortDescription", "Size")),
                invalid(
                        "slug blank",
                        ok.replace("\"bal\"", "\"\""),
                        variant,
                        tuple("translations[tr].slug", "NotBlank"),
                        tuple("translations[tr].slug", "Pattern")),
                invalid(
                        "slug too long",
                        ok.replace("\"bal\"", "\"" + "a".repeat(121) + "\""),
                        variant,
                        tuple("translations[tr].slug", "Size")),
                invalid(
                        "slug format",
                        ok.replace("\"bal\"", "\"Çam-Balı\""),
                        variant,
                        tuple("translations[tr].slug", "Pattern")),
                invalid(
                        "sku blank",
                        ok,
                        variant.replace("BAL-1", ""),
                        tuple("variants[0].sku", "NotBlank"),
                        tuple("variants[0].sku", "Pattern")),
                invalid("sku format", ok, variant.replace("BAL-1", "-bal"), tuple("variants[0].sku", "Pattern")),
                invalid("sku too long", ok, variant.replace("BAL-1", "B".repeat(65)), tuple("variants[0].sku", "Size")),
                invalid("price zero", ok, variant.replace("10.00", "0"), tuple("variants[0].price", "DecimalMin")),
                invalid("price decimals", ok, variant.replace("10.00", "10.001"), tuple("variants[0].price", "Digits")),
                invalid(
                        "price too high",
                        ok,
                        variant.replace("10.00", "10000000.00"),
                        tuple("variants[0].price", "Digits")),
                invalid(
                        "compare at price",
                        ok,
                        variant.replace("}", ",\"compareAtPrice\":\"9.99\"}"),
                        tuple("variants[0].compareAtPrice", "COMPARE_AT_PRICE_NOT_GREATER")),
                invalid(
                        "no size",
                        ok,
                        variant.replace("\"weightGrams\":250,", ""),
                        tuple("variants[0].weightGrams", "VARIANT_SIZE_REQUIRED")),
                invalid(
                        "stock too high",
                        ok,
                        variant.replace("}", ",\"stockQuantity\":1000001}"),
                        tuple("variants[0].stockQuantity", "Max")));
    }

    private static Arguments invalid(String name, String tr, String variant, Tuple... errors) {
        return Arguments.of(name, tr, variant, errors);
    }

    /** Spec §6.2: one negative case per rule, through the real endpoint. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidProducts")
    void productRulesAreValidated(String name, String tr, String variant, Tuple[] errors) {
        String body = """
                {"categoryId":"%s","productType":"HONEY","taxRate":1,"translations":{"tr":%s},"variants":[%s]}""".formatted(UUID.randomUUID(), tr, variant);

        assertFieldErrors(adminPost("/products", body), errors);
    }

    @Test
    void productFieldsAreValidated() {
        String body = productBody(UUID.randomUUID(), "bal", "Bal");
        assertFieldErrors(
                adminPost("/products", body.replace("\"taxRate\":1", "\"taxRate\":8")),
                tuple("taxRate", "TAX_RATE_INVALID"));
        assertFieldErrors(adminPost("/products", body.replace("2025", "1899")), tuple("harvestYear", "Min"));
        assertFieldErrors(
                adminPost("/products", body.replace("{\"tr\"", "{\"en\"")),
                tuple("translations", "LOCALE_UNSUPPORTED"));
        assertFieldErrors(
                adminPost("/products", body.replaceFirst("\"translations\":\\{.*}},", "")),
                tuple("translations", "NotNull"));
        assertFieldErrors(adminPost("/products", body.replace("\"HONEY\"", "null")), tuple("productType", "NotNull"));
    }

    /** Review fix 3: single-line fields allow no control or format characters; long texts keep \n and \t. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("textsWithControlCharacters")
    void textsRejectControlAndFormatCharacters(String field, String json) {
        String body = """
                {"categoryId":"%s","productType":"HONEY","taxRate":1,"originRegion":"Karadeniz",\
                "translations":{"tr":{"slug":"%s","name":"Bal"}}}""".formatted(createCategory(), CatalogFixtures.uniqueSlug("urun"));
        String invalid = field.equals("originRegion")
                ? body.replace("\"Karadeniz\"", json)
                : body.replace("\"name\":\"Bal\"", "\"name\":\"Bal\"," + json);

        assertFieldErrors(adminPost("/products", invalid), tuple(field, "Pattern"));
    }

    static Stream<Arguments> textsWithControlCharacters() {
        return Stream.of(
                Arguments.of("originRegion", "\"Kara\\u0000deniz\""),
                // Inside the text: surrounding whitespace is stripped before the check.
                Arguments.of("originRegion", "\"Kara\\ndeniz\""),
                Arguments.of("translations[tr].shortDescription", "\"shortDescription\":\"Kısa\\u200f\""),
                Arguments.of("translations[tr].description", "\"description\":\"Uzun\\u0000\""),
                Arguments.of("translations[tr].description", "\"description\":\"\\u202eUzun\""),
                Arguments.of("translations[tr].usageWarnings", "\"usageWarnings\":\"Uya\\rrı\""),
                Arguments.of("translations[tr].storageInfo", "\"storageInfo\":\"Serin\\u001b[0m\""));
    }

    @Test
    void textsKeepLineFeedsAndTabsAndNameIsChecked() {
        UUID categoryId = createCategory();
        String slug = CatalogFixtures.uniqueSlug("urun");
        String body = """
                {"categoryId":"%s","productType":"HONEY","taxRate":1,"translations":{"tr":{"slug":"%s","name":"%s",\
                "description":"- bir\\n- iki\\n\\tüç","usageWarnings":"1 yaş altı\\nverilmez","storageInfo":"Serin\\tkuru"}}}""";

        assertFieldErrors(
                adminPost("/products", body.formatted(categoryId, slug, "Bal\\u0000")),
                tuple("translations[tr].name", "Pattern"));
        MvcTestResult created = adminPost("/products", body.formatted(categoryId, slug, "Bal"));

        assertThat(created).hasStatus(201);
        JsonNode tr = body(created).path("translations").path("tr");
        assertThat(tr.path("description").asString()).isEqualTo("- bir\n- iki\n\tüç");
        assertThat(tr.path("usageWarnings").asString()).isEqualTo("1 yaş altı\nverilmez");
        assertThat(tr.path("storageInfo").asString()).isEqualTo("Serin\tkuru");
        String id = body(created).path("id").asString();
        assertFieldErrors(
                adminPut(
                        "/products/" + id,
                        updateBody(categoryId, slug, "Bal", 0).replace("Ege", "E\\u0000ge")),
                tuple("originRegion", "Pattern"));
        // The admin list's search text too.
        assertFieldErrors(adminGet("/products?q=bal%00"), tuple("q", "Pattern"));
    }

    private List<CatalogAdminAction> actions() {
        return events.stream(CatalogAdminAction.class)
                .filter(action -> action.actorUserId().equals(adminId))
                .toList();
    }
}
