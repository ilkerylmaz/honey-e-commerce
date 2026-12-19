package com.kovan.shop.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.TestUsers;
import com.kovan.shop.catalog.CatalogAdminAction.Action;
import com.kovan.shop.catalog.CatalogAdminAction.EntityType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** Category management (spec F2 §6, acceptance criterion 24): CRUD, slug uniqueness, versions, deletion, events. */
@RecordApplicationEvents
class AdminCategoryTest extends CatalogApiTest {

    @Autowired
    private ApplicationEvents events;

    @Test
    void createListUpdateAndDelete() {
        String slug = CatalogFixtures.uniqueSlug("kat");
        MvcTestResult created = adminPost("/categories", categoryBody(slug, true));

        assertThat(created).hasStatus(201);
        JsonNode category = body(created);
        String id = category.path("id").asString();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(ADMIN + "/categories/" + id);
        assertThat(category.path("isActive").asBoolean()).isTrue();
        assertThat(category.path("sortOrder").asInt()).isEqualTo(3);
        assertThat(category.path("productCount").asLong()).isZero();
        assertThat(category.path("version").asLong()).isZero();
        assertThat(category.path("translations").path("tr").path("slug").asString())
                .isEqualTo(slug);
        assertThat(category.path("translations").path("tr").path("description").asString())
                .isEqualTo("Ham bal");
        assertThat(getOk(CATEGORIES).findValuesAsString("slug")).contains(slug);

        String newSlug = CatalogFixtures.uniqueSlug("kat");
        MvcTestResult updated = adminPut("/categories/" + id, """
                {"sortOrder":1,"isActive":false,"translations":{"tr":{"slug":"%s","name":"Polen"}},"version":0}""".formatted(newSlug));

        assertThat(updated).hasStatusOk();
        assertThat(body(updated).path("version").asLong()).isEqualTo(1);
        assertThat(body(updated).path("isActive").asBoolean()).isFalse();
        assertThat(body(updated).path("translations").path("tr").path("name").asString())
                .isEqualTo("Polen");
        assertThat(body(updated)
                        .path("translations")
                        .path("tr")
                        .path("description")
                        .isNull())
                .isTrue();
        // Inactive: still in the admin list, gone from the storefront.
        assertThat(body(adminGet("/categories")).findValuesAsString("id")).contains(id);
        assertThat(getOk(CATEGORIES).findValuesAsString("slug")).doesNotContain(slug, newSlug);

        assertThat(adminDelete("/categories/" + id)).hasStatus(204);
        assertThat(body(adminGet("/categories")).findValuesAsString("id")).doesNotContain(id);
        assertProblem(adminDelete("/categories/" + id), 404, "RESOURCE_NOT_FOUND");

        List<CatalogAdminAction> actions = actions();
        assertThat(actions)
                .extracting(CatalogAdminAction::action)
                .containsExactly(Action.CATEGORY_CREATED, Action.CATEGORY_UPDATED, Action.CATEGORY_DELETED);
        assertThat(actions).allSatisfy(action -> {
            assertThat(action.entityType()).isEqualTo(EntityType.CATEGORY);
            assertThat(action.entityId()).isEqualTo(UUID.fromString(id));
        });
        assertThat(actions.get(0).before()).isEmpty();
        assertThat(actions.get(0).after()).containsEntry("slug", slug).containsEntry("isActive", true);
        assertThat(actions.get(1).before()).containsEntry("slug", slug).containsEntry("sortOrder", 3);
        assertThat(actions.get(1).after())
                .containsEntry("slug", newSlug)
                .containsEntry("isActive", false)
                .doesNotContainKey("description");
        assertThat(actions.get(2).after()).isEmpty();
    }

    @Test
    void listShowsTranslationsAndAllProducts() {
        UUID categoryId = createCategory();
        fixtures.product(categoryId).active(false).create();
        fixtures.product(categoryId).variant(250, null, "10.00").create();

        JsonNode mine = null;
        for (JsonNode category : body(adminGet("/categories"))) {
            if (category.path("id").asString().equals(categoryId.toString())) {
                mine = category;
            }
        }

        assertThat(mine).isNotNull();
        assertThat(mine.path("productCount").asLong()).isEqualTo(2);
        assertThat(mine.path("translations").path("tr").path("name").asString()).isEqualTo("Bal");
        assertThat(mine.has("updatedAt")).isTrue();
    }

    @Test
    void slugsAreUnique() {
        String slug = CatalogFixtures.uniqueSlug("kat");
        assertThat(adminPost("/categories", categoryBody(slug, true))).hasStatus(201);

        assertProblem(adminPost("/categories", categoryBody(slug, false)), 409, "CATEGORY_SLUG_TAKEN");

        UUID other = createCategory();
        assertProblem(
                adminPut("/categories/" + other, categoryBody(slug, true).replace("}}}", "}},\"version\":0}")),
                409,
                "CATEGORY_SLUG_TAKEN");
    }

    @Test
    void updateNeedsTheCurrentVersion() {
        UUID id = createCategory();
        String update = """
                {"sortOrder":1,"isActive":true,"translations":{"tr":{"slug":"%s","name":"Bal"}},"version":%d}""";
        String slug = CatalogFixtures.uniqueSlug("kat");

        assertThat(adminPut("/categories/" + id, update.formatted(slug, 0))).hasStatusOk();
        assertProblem(adminPut("/categories/" + id, update.formatted(slug, 0)), 409, "CONCURRENT_MODIFICATION");
        // Keeping its own slug is fine.
        assertThat(adminPut("/categories/" + id, update.formatted(slug, 1))).hasStatusOk();
        assertProblem(
                adminPut("/categories/" + UUID.randomUUID(), update.formatted(slug, 0)), 404, "RESOURCE_NOT_FOUND");
    }

    /** The access token still has the permission, the account has not. */
    @Test
    void anOldTokenDeletesNothing() {
        UUID id = createCategory();

        TestUsers.removeRoles(jdbc, adminId);
        assertProblem(adminDelete("/categories/" + id), 403, "AUTH_ACCESS_DENIED");
        TestUsers.ban(jdbc, adminId);
        assertProblem(adminDelete("/categories/" + id), 403, "AUTH_ACCOUNT_DISABLED");

        assertThat(jdbc.sql("SELECT count(*) FROM shop.categories WHERE id = :id")
                        .param("id", id)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void categoryWithProductsCannotBeDeleted() {
        UUID id = createCategory();
        fixtures.product(id).active(false).create();

        assertProblem(adminDelete("/categories/" + id), 409, "CATEGORY_NOT_EMPTY");
        assertThat(actions()).extracting(CatalogAdminAction::action).containsExactly(Action.CATEGORY_CREATED);
    }

    @Test
    void requestsAreValidated() {
        assertFieldErrors(adminPost("/categories", """
                {"sortOrder":0,"isActive":true}"""), tuple("translations", "NotNull"));
        assertFieldErrors(adminPost("/categories", """
                {"sortOrder":0,"isActive":true,"translations":{"en":{"slug":"honey","name":"Honey"}}}"""), tuple("translations", "LOCALE_UNSUPPORTED"));
        assertFieldErrors(
                adminPost("/categories", """
                {"sortOrder":0,"isActive":true,"translations":{"tr":{"slug":"Bal Kategorisi","name":" "}}}"""),
                tuple("translations[tr].slug", "Pattern"),
                tuple("translations[tr].name", "NotBlank"));
        assertFieldErrors(
                adminPost("/categories", categoryBody("a".repeat(121), true)), tuple("translations[tr].slug", "Size"));
        assertFieldErrors(
                adminPut("/categories/" + UUID.randomUUID(), categoryBody(CatalogFixtures.uniqueSlug("k"), true)),
                tuple("version", "NotNull"));
    }

    /** Review fix 3: no control or format characters; a description keeps line feeds and tabs. */
    @Test
    void textsRejectControlAndFormatCharacters() {
        String body = """
                {"sortOrder":0,"isActive":true,"translations":{"tr":{"slug":"%s","name":"%s","description":"%s"}}}""";

        assertFieldErrors(
                adminPost("/categories", body.formatted(CatalogFixtures.uniqueSlug("kat"), "Bal\\u0000", "x")),
                tuple("translations[tr].name", "Pattern"));
        assertFieldErrors(
                adminPost("/categories", body.formatted(CatalogFixtures.uniqueSlug("kat"), "Bal\\u202e", "x")),
                tuple("translations[tr].name", "Pattern"));
        assertFieldErrors(
                adminPost("/categories", body.formatted(CatalogFixtures.uniqueSlug("kat"), "Bal", "Ham\\u0007")),
                tuple("translations[tr].description", "Pattern"));
        UUID id = createCategory();
        assertFieldErrors(
                adminPut(
                        "/categories/" + id,
                        body.formatted(CatalogFixtures.uniqueSlug("kat"), "Bal\\tBal", "x")
                                .replace("}}}", "}},\"version\":0}")),
                tuple("translations[tr].name", "Pattern"));

        MvcTestResult created = adminPost(
                "/categories", body.formatted(CatalogFixtures.uniqueSlug("kat"), "Bal", "Satır 1\\n\\tSatır 2"));
        assertThat(created).hasStatus(201);
        assertThat(body(created)
                        .path("translations")
                        .path("tr")
                        .path("description")
                        .asString())
                .isEqualTo("Satır 1\n\tSatır 2");
    }

    private List<CatalogAdminAction> actions() {
        return events.stream(CatalogAdminAction.class)
                .filter(action -> action.actorUserId().equals(adminId))
                .toList();
    }
}
