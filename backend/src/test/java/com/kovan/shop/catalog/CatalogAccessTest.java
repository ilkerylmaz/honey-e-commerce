package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.IntegrationTest;
import com.kovan.shop.MutableClock;
import com.kovan.shop.TestUsers;
import com.kovan.shop.common.domain.Permissions;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The catalog contract before its implementation (F2 2.2): who may call which endpoint (spec §10 criterion 16), the
 * public reads, request validation with the catalog's own field codes, and money as a string. These tests only look at
 * what happens before a request reaches a handler; the handlers have their own tests.
 */
class CatalogAccessTest extends IntegrationTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final String CATEGORY = """
            {"sortOrder":0,"isActive":true,"translations":{"tr":{"slug":"bal","name":"Bal"}}}""";
    private static final String CATEGORY_UPDATE = """
            {"sortOrder":0,"isActive":true,"translations":{"tr":{"slug":"bal","name":"Bal"}},"version":0}""";
    private static final String VARIANT = """
            {"sku":"KB-250","weightGrams":250,"packaging":"GLASS","price":"349.9","compareAtPrice":"400"}""";
    private static final String VARIANT_UPDATE = """
            {"sku":"KB-250","weightGrams":250,"price":"349.90","lowStockThreshold":5,"sortOrder":0,"isActive":true,\
            "version":0}""";
    private static final String PRODUCT = """
            {"categoryId":"%s","productType":"HONEY","taxRate":1,"translations":{"tr":{"slug":"kestane-bali",\
            "name":"Kestane Balı"}},"variants":[%s]}""".formatted(ID, VARIANT);
    private static final String PRODUCT_UPDATE = """
            {"categoryId":"%s","productType":"HONEY","taxRate":1,"isFeatured":false,"translations":{"tr":\
            {"slug":"kestane-bali","name":"Kestane Balı"}},"version":0}""".formatted(ID);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcClient jdbc;

    /** Every admin catalog endpoint with a body that passes validation. */
    record Endpoint(HttpMethod method, String path, String json, boolean multipart) {

        static Endpoint json(HttpMethod method, String path, String json) {
            return new Endpoint(method, path, json, false);
        }

        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    static Stream<Endpoint> adminEndpoints() {
        String admin = "/api/v1/admin";
        return Stream.of(
                Endpoint.json(HttpMethod.GET, admin + "/categories", null),
                Endpoint.json(HttpMethod.POST, admin + "/categories", CATEGORY),
                Endpoint.json(HttpMethod.PUT, admin + "/categories/" + ID, CATEGORY_UPDATE),
                Endpoint.json(HttpMethod.DELETE, admin + "/categories/" + ID, null),
                Endpoint.json(HttpMethod.GET, admin + "/products?q=bal&status=out_of_stock&page=0&size=20", null),
                Endpoint.json(HttpMethod.GET, admin + "/products/" + ID, null),
                Endpoint.json(HttpMethod.POST, admin + "/products", PRODUCT),
                Endpoint.json(HttpMethod.PUT, admin + "/products/" + ID, PRODUCT_UPDATE),
                Endpoint.json(HttpMethod.PATCH, admin + "/products/" + ID + "/active", """
                        {"isActive":true,"version":0}"""),
                Endpoint.json(HttpMethod.POST, admin + "/products/" + ID + "/variants", VARIANT),
                Endpoint.json(HttpMethod.PUT, admin + "/variants/" + ID, VARIANT_UPDATE),
                Endpoint.json(HttpMethod.PUT, admin + "/variants/" + ID + "/stock", """
                        {"quantity":40,"version":0}"""),
                new Endpoint(HttpMethod.POST, admin + "/products/" + ID + "/images", null, true),
                Endpoint.json(HttpMethod.PUT, admin + "/products/" + ID + "/images/order", """
                        {"imageIds":["%s"]}""".formatted(ID)),
                Endpoint.json(HttpMethod.PATCH, admin + "/images/" + ID, """
                        {"altText":"Kavanoz"}"""),
                Endpoint.json(HttpMethod.DELETE, admin + "/images/" + ID, null));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("adminEndpoints")
    void adminEndpointsNeedAToken(Endpoint endpoint) {
        assertProblem(call(endpoint, null), 401, "AUTH_UNAUTHENTICATED");
    }

    /** A customer has no admin permission at all: the URL rule in SecurityConfig stops the request. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("adminEndpoints")
    void adminEndpointsDenyCustomers(Endpoint endpoint) {
        assertProblem(call(endpoint, token()), 403, "AUTH_ACCESS_DENIED");
    }

    /** Another admin permission passes the URL rule; the controller's @PreAuthorize must stop it. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("adminEndpoints")
    void adminEndpointsDenyOtherAdminPermissions(Endpoint endpoint) {
        List<String> others = Permissions.ALL.stream()
                .filter(permission -> !permission.equals(Permissions.CATALOG_WRITE))
                .toList();

        assertProblem(call(endpoint, token(others.toArray(String[]::new))), 403, "AUTH_ACCESS_DENIED");
    }

    /**
     * The positive control: with catalog:write security lets the request through. What the handler then answers (a
     * business error for the made-up ids, or success) is up to the implementation tests. The admin exists: deletions
     * look the account up.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("adminEndpoints")
    void catalogWriteReachesTheHandler(Endpoint endpoint) {
        assertThat(call(endpoint, token(TestUsers.insertAdmin(jdbc), Permissions.CATALOG_WRITE))
                        .getResponse()
                        .getStatus())
                .isNotIn(401, 403);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api/v1/categories",
                "/api/v1/products",
                "/api/v1/products?category=bal&type=HONEY&type=POLLEN&weight=250&weight=1000&packaging=GLASS"
                        + "&origin=Zonguldak&harvestYear=2026&featured=true&q=kestane&sort=relevance&page=0&size=48",
                "/api/v1/products?type=HONEY,POLLEN",
                "/api/v1/products/filters",
                "/api/v1/products/filters?category=bal&type=HONEY&type=POLLEN",
                "/api/v1/products/kestane-bali"
            })
    void publicReadsNeedNoToken(String path) {
        MvcTestResult anonymous = mvc.get().uri(path).exchange();
        // An expired or broken token is ignored, as on the other public endpoints.
        MvcTestResult brokenToken = mvc.get()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt")
                .exchange();

        for (MvcTestResult result : List.of(anonymous, brokenToken)) {
            assertThat(result.getResponse().getStatus()).isNotIn(400, 401, 403);
        }
    }

    @Test
    void expiredTokenIsIgnoredOnPublicReads() {
        String token = token();
        clock.advance(Duration.ofMinutes(16));
        try {
            assertThat(get("/api/v1/products", token).getResponse().getStatus()).isNotIn(401, 403);
        } finally {
            clock.reset();
        }
    }

    /** permitAll is for GET only: writing to the public paths is not public. */
    @Test
    void publicPathsAreReadOnly() {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PRODUCT)
                        .exchange(),
                401,
                "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.put().uri("/api/v1/products/kestane-bali").exchange(), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.delete().uri("/api/v1/categories").exchange(), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.post().uri("/api/v1/categories").exchange(), 401, "AUTH_UNAUTHENTICATED");
        // Nothing next to them became public.
        assertProblem(mvc.get().uri("/api/v1/productsx").exchange(), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.get().uri("/api/v1/categories/x").exchange(), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void productListValidatesItsQuery() {
        assertFieldErrors(mvc.get().uri("/api/v1/products?size=49").exchange(), tuple("size", "Max"));
        assertFieldErrors(mvc.get().uri("/api/v1/products?size=0").exchange(), tuple("size", "Min"));
        assertFieldErrors(mvc.get().uri("/api/v1/products?page=-1").exchange(), tuple("page", "Min"));
        assertFieldErrors(mvc.get().uri("/api/v1/products?q=a").exchange(), tuple("q", "Size"));
        // Trimmed before validation.
        assertFieldErrors(mvc.get().uri("/api/v1/products").param("q", " a ").exchange(), tuple("q", "Size"));
        assertFieldErrors(mvc.get().uri("/api/v1/products?q=" + "a".repeat(101)).exchange(), tuple("q", "Size"));
    }

    /** Only the exact public paths are public; anything deeper or sideways needs a token. */
    @Test
    void onlyTheExactPublicPathsArePublic() {
        assertProblem(mvc.get().uri("/api/v1/products/a/b").exchange(), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.get().uri("/api/v1/products/kestane-bali/variants").exchange(), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(mvc.get().uri("/api/v1/categories/bal/products").exchange(), 401, "AUTH_UNAUTHENTICATED");
    }

    /** Path tricks must not reach the admin API through the public rule. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api/v1/products/..;/admin/products",
                "/api/v1/products/%2e%2e/admin/products",
                "/api/v1/products/%2E%2E/admin/products",
                "/api/v1/products/..%2Fadmin%2Fproducts",
                "/api/v1/products/../admin/products"
            })
    void traversalDoesNotReachTheAdminApi(String path) {
        MvcTestResult result = mvc.get().uri(URI.create(path)).exchange();

        assertThat(result.getResponse().getStatus()).as(path).isIn(400, 401);
    }

    /** HEAD is not GET for the security rules: the public catalog only answers GET without a token. */
    @Test
    void headOnThePublicCatalogNeedsAToken() {
        assertThat(mvc.head().uri("/api/v1/products").exchange()).hasStatus(401);
    }

    @Test
    void unknownEnumValuesAreValidationErrors() {
        assertProblem(mvc.get().uri("/api/v1/products?type=HONEY&type=NECTAR").exchange(), 400, "VALIDATION_FAILED");
        assertProblem(mvc.get().uri("/api/v1/products?packaging=BOX").exchange(), 400, "VALIDATION_FAILED");
        assertProblem(mvc.get().uri("/api/v1/products?sort=price").exchange(), 400, "VALIDATION_FAILED");
        assertProblem(mvc.get().uri("/api/v1/products/filters?type=NECTAR").exchange(), 400, "VALIDATION_FAILED");
    }

    @Test
    void multiValueFiltersAreBounded() {
        String elevenTypes = "type=HONEY&".repeat(11);
        assertFieldErrors(mvc.get().uri("/api/v1/products?" + elevenTypes).exchange(), tuple("type", "Size"));
        assertFieldErrors(
                mvc.get().uri("/api/v1/products/filters?" + elevenTypes).exchange(), tuple("type", "Size"));
        assertFieldErrors(
                mvc.get().uri("/api/v1/products?" + "weight=250&".repeat(11)).exchange(), tuple("weight", "Size"));
        assertFieldErrors(
                mvc.get()
                        .uri("/api/v1/products?" + "harvestYear=2026&".repeat(11))
                        .exchange(),
                tuple("harvestYear", "Size"));
        assertFieldErrors(
                mvc.get()
                        .uri("/api/v1/products?" + "packaging=GLASS&".repeat(11))
                        .exchange(),
                tuple("packaging", "Size"));
        assertFieldErrors(
                mvc.get().uri("/api/v1/products?" + "origin=Ege&".repeat(11)).exchange(), tuple("origin", "Size"));
        // Ten values are fine.
        assertPassesValidation(
                mvc.get().uri("/api/v1/products?" + "type=HONEY&".repeat(10)).exchange());
    }

    @Test
    void textFiltersAndPagesAreBounded() {
        String longText = "a".repeat(101);
        // Category slugs may be as long as the admin accepts them (SLUG_MAX, 120); one more is rejected.
        String tooLongSlug = "a".repeat(121);
        assertProblem(
                mvc.get().uri("/api/v1/products").param("origin", longText).exchange(), 400, "VALIDATION_FAILED");
        assertFieldErrors(
                mvc.get().uri("/api/v1/products").param("category", tooLongSlug).exchange(), tuple("category", "Size"));
        assertFieldErrors(
                mvc.get()
                        .uri("/api/v1/products/filters")
                        .param("category", tooLongSlug)
                        .exchange(),
                tuple("category", "Size"));
        assertPassesValidation(mvc.get()
                .uri("/api/v1/products")
                .param("category", "a".repeat(120))
                .exchange());
        assertPassesValidation(mvc.get()
                .uri("/api/v1/products/filters")
                .param("category", "a".repeat(120))
                .exchange());
        assertFieldErrors(mvc.get().uri("/api/v1/products?page=1001").exchange(), tuple("page", "Max"));
        assertPassesValidation(mvc.get().uri("/api/v1/products?page=1000").exchange());
        assertFieldErrors(
                mvc.get()
                        .uri("/api/v1/admin/products?page=1001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Permissions.CATALOG_WRITE))
                        .exchange(),
                tuple("page", "Max"));
    }

    /** Money input is bounded before it is parsed into something huge (MoneyModule). */
    @ParameterizedTest
    @ValueSource(strings = {"\"1e999999999\"", "1e999999999", "\"-1e-999999999\""})
    void absurdMoneyIsRejected(String price) {
        assertProblem(
                post("/api/v1/admin/products/" + ID + "/variants", VARIANT.replace("\"349.9\"", price)),
                400,
                "VALIDATION_FAILED");
    }

    @Test
    void hugeMoneyStringIsRejected() {
        String digits = "9".repeat(100_000);

        assertProblem(
                post("/api/v1/admin/products/" + ID + "/variants", VARIANT.replace("349.9", digits)),
                400,
                "VALIDATION_FAILED");
    }

    @Test
    void translationValuesMustNotBeNull() {
        assertFieldErrors(post("/api/v1/admin/categories", """
                        {"sortOrder":0,"isActive":true,"translations":{"tr":null}}"""), tuple("translations[tr]", "NotNull"));
        assertFieldErrors(
                post("/api/v1/admin/products", PRODUCT.replaceFirst("\\{\"tr\":\\{[^}]*}", "{\"tr\":null")),
                tuple("translations[tr]", "NotNull"));
    }

    @Test
    void translationsOtherThanTrAreUnsupported() {
        MvcTestResult result = post("/api/v1/admin/categories", """
                {"sortOrder":0,"isActive":true,"translations":{"en":{"slug":"honey","name":"Honey"}}}""");

        assertFieldErrors(result, tuple("translations", "LOCALE_UNSUPPORTED"));
    }

    @Test
    void crossFieldRulesReportTheirOwnCodes() {
        MvcTestResult result = post("/api/v1/admin/products/" + ID + "/variants", """
                {"sku":"KB-250","price":"100.00","compareAtPrice":"100.00"}""");

        assertFieldErrors(
                result,
                tuple("compareAtPrice", "COMPARE_AT_PRICE_NOT_GREATER"),
                tuple("weightGrams", "VARIANT_SIZE_REQUIRED"));
    }

    @Test
    void taxRateReportsItsOwnCode() {
        MvcTestResult result = post("/api/v1/admin/products", PRODUCT.replace("\"taxRate\":1", "\"taxRate\":18"));

        assertFieldErrors(result, tuple("taxRate", "TAX_RATE_INVALID"));
    }

    @Test
    void priceWithMoreThanTwoDecimalsIsInvalid() {
        assertFieldErrors(
                post("/api/v1/admin/products/" + ID + "/variants", VARIANT.replace("\"349.9\"", "\"349.999\"")),
                tuple("price", "Digits"));
    }

    @Test
    void negativeStockIsInvalid() {
        MvcTestResult result = put("/api/v1/admin/variants/" + ID + "/stock", """
                {"quantity":-1,"version":0}""");

        assertFieldErrors(result, tuple("quantity", "Min"));
    }

    @Test
    void altTextOfAnUploadIsLimited() {
        MvcTestResult result = mvc.post()
                .uri("/api/v1/admin/products/" + ID + "/images")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Permissions.CATALOG_WRITE))
                .multipart()
                .file(image())
                .file(new MockMultipartFile(
                        "altText",
                        "",
                        MediaType.TEXT_PLAIN_VALUE,
                        "x".repeat(201).getBytes()))
                .exchange();

        assertFieldErrors(result, tuple("altText", "Size"));
    }

    /** The application's JsonMapper writes money as a string with two decimals (ADR-0006). */
    @Test
    void applicationJsonMapperWritesMoneyAsString() {
        assertThat(jsonMapper.writeValueAsString(new java.math.BigDecimal("349.9")))
                .isEqualTo("\"349.90\"");
    }

    /** The contract as the frontend sees it: money is a decimal string, and stock never reaches the storefront. */
    @Test
    void openApiDocumentDescribesTheCatalogContract() {
        MvcTestResult result = mvc.get().uri("/v3/api-docs").exchange();
        assertThat(result).hasStatusOk();
        JsonNode schemas = jsonMapper
                .readTree(result.getResponse().getContentAsByteArray())
                .path("components")
                .path("schemas");

        for (String[] money : new String[][] {
            {"VariantResponse", "price"},
            {"VariantResponse", "compareAtPrice"},
            {"ProductSummaryResponse", "priceFrom"},
            {"AdminVariantResponse", "price"},
            {"VariantCreateRequest", "price"},
            {"VariantUpdateRequest", "compareAtPrice"}
        }) {
            JsonNode property = schemas.path(money[0]).path("properties").path(money[1]);
            assertThat(property.path("type").asString())
                    .as(money[0] + "." + money[1])
                    .isEqualTo("string");
            assertThat(property.path("format").asString())
                    .as(money[0] + "." + money[1])
                    .isEqualTo("decimal");
        }
        JsonNode publicVariant = schemas.path("VariantResponse").path("properties");
        assertThat(publicVariant.has("price")).isTrue();
        assertThat(publicVariant.has("stockQuantity")).isFalse();
        assertThat(publicVariant.has("taxRate")).isFalse();
        assertThat(publicVariant.has("lowStockThreshold")).isFalse();
        assertThat(schemas.path("AdminVariantResponse").path("properties").has("stockQuantity"))
                .isTrue();

        // The public shapes are pinned: a new field there is a deliberate contract change.
        assertThat(propertyNames(schemas, "VariantResponse"))
                .containsExactlyInAnyOrder(
                        "id", "sku", "weightGrams", "volumeMl", "packaging", "price", "compareAtPrice", "stockStatus");
        assertThat(propertyNames(schemas, "ImageResponse"))
                .containsExactlyInAnyOrder("id", "url", "altText", "sortOrder");
        assertThat(propertyNames(schemas, "ProductSummaryResponse"))
                .containsExactlyInAnyOrder(
                        "id",
                        "slug",
                        "name",
                        "shortDescription",
                        "productType",
                        "category",
                        "coverImage",
                        "priceFrom",
                        "compareAtPriceFrom",
                        "hasMultipleVariants",
                        "singleVariantId",
                        "stockStatus",
                        "isFeatured");
        // Admin images have their own type, so admin-only fields can never leak into the storefront.
        assertThat(schemas.path("AdminProductResponse")
                        .path("properties")
                        .path("images")
                        .path("items")
                        .path("$ref")
                        .asString())
                .endsWith("/AdminImageResponse");

        // Enums are shared named schemas, referenced where they are used.
        for (String name : List.of("ProductType", "Packaging", "StockStatus", "ProductSort", "AdminProductStatus")) {
            assertThat(schemas.path(name).path("enum").isArray()).as(name).isTrue();
        }
        assertThat(schemas.path("VariantResponse")
                        .path("properties")
                        .path("packaging")
                        .toString())
                .contains("#/components/schemas/Packaging");
        assertThat(schemas.path("ProductSummaryResponse")
                        .path("properties")
                        .path("productType")
                        .toString())
                .contains("#/components/schemas/ProductType");
    }

    private static List<String> propertyNames(JsonNode schemas, String schema) {
        return List.copyOf(schemas.path(schema).path("properties").propertyNames());
    }

    private MvcTestResult call(Endpoint endpoint, String token) {
        String authorization = token == null ? null : "Bearer " + token;
        if (endpoint.multipart()) {
            var request = mvc.post().uri(endpoint.path()).multipart().file(image());
            if (authorization != null) {
                request.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            return request.exchange();
        }
        MockMvcRequestBuilder request = mvc.method(endpoint.method()).uri(endpoint.path());
        if (endpoint.json() != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(endpoint.json());
        }
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    private MvcTestResult get(String path, String token) {
        return mvc.get()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Permissions.CATALOG_WRITE))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private MvcTestResult put(String path, String json) {
        return mvc.put()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Permissions.CATALOG_WRITE))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private static MockMultipartFile image() {
        return new MockMultipartFile(
                "file", "bal.png", MediaType.IMAGE_PNG_VALUE, new byte[] {(byte) 0x89, 'P', 'N', 'G'});
    }

    /** An access token as AuthService issues it, with the given permissions. The user need not exist. */
    private String token(String... permissions) {
        return token(UUID.randomUUID(), permissions);
    }

    private String token(UUID userId, String... permissions) {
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
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    /** Validation let the request through; what the handler answers is up to the implementation tests. */
    private static void assertPassesValidation(MvcTestResult result) {
        assertThat(result.getResponse().getStatus()).isNotEqualTo(400);
    }

    private static void assertFieldErrors(MvcTestResult result, org.assertj.core.groups.Tuple... errors) {
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(errors);
    }
}
