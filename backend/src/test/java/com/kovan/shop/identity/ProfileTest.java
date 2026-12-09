package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** GET and PATCH /me — spec §6, §6.2, acceptance criterion 23. */
class ProfileTest extends AuthApiTest {

    private static final String PHONE = "+905321234567";

    /** Criterion 23: the profile with roles and permissions; nothing about passwords, tokens or the lockout. */
    @Test
    void profileShowsTheAccountWithoutSecrets() {
        Session session = newSession();

        MvcTestResult result = getAs(session.accessToken(), ME);

        assertThat(result).hasStatusOk();
        JsonNode body = body(result);
        assertThat(body.propertyNames())
                .containsExactlyInAnyOrder(
                        "id",
                        "email",
                        "firstName",
                        "lastName",
                        "phone",
                        "emailVerified",
                        "commercialMessageConsent",
                        "roles",
                        "permissions",
                        "createdAt");
        assertThat(body.get("id").asString()).isEqualTo(session.userId().toString());
        assertThat(body.get("email").asString()).isEqualTo(session.email());
        assertThat(body.get("firstName").asString()).isEqualTo("Ayşe");
        assertThat(body.get("lastName").asString()).isEqualTo("Yılmaz");
        assertThat(body.get("phone").isNull()).isTrue();
        assertThat(body.get("emailVerified").asBoolean()).isFalse();
        assertThat(body.get("commercialMessageConsent").asBoolean()).isFalse();
        assertThat(body.get("roles").valueStream().map(JsonNode::asString)).containsExactly("CUSTOMER");
        assertThat(body.get("permissions").isEmpty()).isTrue();
        String text = new String(result.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(text).doesNotContain("$2a$", "bcrypt", session.refreshToken(), session.accessToken());
    }

    @Test
    void adminProfileListsThePermissions() {
        Session admin = activeAdminSession();

        JsonNode body = body(getAs(admin.accessToken(), ME));

        assertThat(body.get("roles").valueStream().map(JsonNode::asString)).containsExactly("ADMIN", "CUSTOMER");
        assertThat(body.get("permissions").valueStream().map(JsonNode::asString))
                .hasSize(6)
                .contains("catalog:write");
    }

    @Test
    void patchChangesOnlyTheGivenFields() {
        Session session = newSession();

        MvcTestResult renamed = patchAs(
                session.accessToken(), ME, "{\"firstName\":\"  Zeynep Nur \",\"phone\":\"%s\"}".formatted(PHONE));

        assertThat(renamed).hasStatusOk();
        assertThat(body(renamed).get("firstName").asString()).isEqualTo("Zeynep Nur");
        assertThat(body(renamed).get("lastName").asString()).isEqualTo("Yılmaz");
        assertThat(body(renamed).get("phone").asString()).isEqualTo(PHONE);

        // Absent and null leave fields alone.
        MvcTestResult unchanged =
                patchAs(session.accessToken(), ME, "{\"firstName\":null,\"commercialMessageConsent\":null}");
        assertThat(unchanged).hasStatusOk();
        assertThat(body(unchanged).get("firstName").asString()).isEqualTo("Zeynep Nur");
        assertThat(body(unchanged).get("phone").asString()).isEqualTo(PHONE);
        assertThat(patchAs(session.accessToken(), ME, "{}")).hasStatusOk();

        // "" clears the phone.
        MvcTestResult cleared = patchAs(session.accessToken(), ME, "{\"phone\":\"\"}");
        assertThat(cleared).hasStatusOk();
        assertThat(body(cleared).get("phone").isNull()).isTrue();
        Map<String, Object> row = jdbc.sql("SELECT first_name, last_name, phone FROM shop.users WHERE id = :id")
                .param("id", session.userId())
                .query()
                .singleRow();
        assertThat(row)
                .containsEntry("first_name", "Zeynep Nur")
                .containsEntry("last_name", "Yılmaz")
                .containsEntry("phone", null);
        assertThat(body(getAs(session.accessToken(), ME)).get("firstName").asString())
                .isEqualTo("Zeynep Nur");
    }

    @Test
    void invalidFieldsAreRejected() {
        Session session = newSession();

        assertFieldError(patchAs(session.accessToken(), ME, "{\"phone\":\"05321234567\"}"), "phone", "Phone");
        assertFieldError(patchAs(session.accessToken(), ME, "{\"phone\":\"+90532123456\"}"), "phone", "Phone");
        assertFieldError(
                patchAs(session.accessToken(), ME, "{\"firstName\":\"Ayşe2\"}"),
                "firstName",
                "NAME_INVALID_CHARACTERS");
        assertFieldError(
                patchAs(session.accessToken(), ME, "{\"lastName\":\"<b>Yılmaz</b>\"}"),
                "lastName",
                "NAME_INVALID_CHARACTERS");
        assertFieldError(patchAs(session.accessToken(), ME, "{\"firstName\":\"   \"}"), "firstName", "Size");
        assertFieldError(
                patchAs(session.accessToken(), ME, "{\"lastName\":\"%s\"}".formatted("a".repeat(51))),
                "lastName",
                "Size");
        // Control and format characters: a clean 400, never a database error.
        assertFieldError(
                patchAs(session.accessToken(), ME, "{\"firstName\":\"Ay\\u0000şe\"}"),
                "firstName",
                "NAME_INVALID_CHARACTERS");
        assertFieldError(
                patchAs(session.accessToken(), ME, "{\"lastName\":\"Yıl\\u202Emaz\"}"),
                "lastName",
                "NAME_INVALID_CHARACTERS");
        assertFieldError(patchAs(session.accessToken(), ME, "{\"phone\":\"+905321234\\u00006\"}"), "phone", "Phone");

        assertThat(body(getAs(session.accessToken(), ME)).get("firstName").asString())
                .isEqualTo("Ayşe");
    }

    /** A consent given for an older text is renewed for the current one when the user confirms it. */
    @Test
    void consentForAnOlderDocumentVersionIsRenewed() {
        Session session = newSession();
        jdbc.sql("""
                        INSERT INTO shop.user_consents (user_id, type, document_version, granted_at, ip)
                        VALUES (:id, 'COMMERCIAL_MESSAGE', '0.9', now() - interval '1 day', '10.0.0.9')
                        """).param("id", session.userId()).update();

        assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":true}"))
                .hasStatusOk();

        assertThat(consents(session.userId()))
                .extracting(c -> c.get("document_version"), c -> c.get("ip"), c -> c.get("revoked"))
                .containsExactly(tuple("0.9", "10.0.0.9", true), tuple("1.0", "127.0.0.1", false));
        // Confirming again changes nothing.
        assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":true}"))
                .hasStatusOk();
        assertThat(consents(session.userId())).hasSize(2);
    }

    /** The consent is evidence: giving writes a row with version and IP, withdrawing closes it, repeating writes none. */
    @Test
    void commercialMessageConsentIsGivenAndWithdrawn() {
        Session session = newSession();

        MvcTestResult given = patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":true}");
        assertThat(given).hasStatusOk();
        assertThat(body(given).get("commercialMessageConsent").asBoolean()).isTrue();
        assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":true}"))
                .hasStatusOk();
        assertThat(consents(session.userId()))
                .extracting(c -> c.get("document_version"), c -> c.get("ip"), c -> c.get("revoked"))
                .containsExactly(tuple("1.0", "127.0.0.1", false));

        MvcTestResult withdrawn = patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":false}");
        assertThat(withdrawn).hasStatusOk();
        assertThat(body(withdrawn).get("commercialMessageConsent").asBoolean()).isFalse();
        assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":false}"))
                .hasStatusOk();
        assertThat(consents(session.userId())).extracting(c -> c.get("revoked")).containsExactly(true);

        assertThat(patchAs(session.accessToken(), ME, "{\"commercialMessageConsent\":true}"))
                .hasStatusOk();
        assertThat(consents(session.userId())).extracting(c -> c.get("revoked")).containsExactly(true, false);
        assertThat(body(getAs(session.accessToken(), ME))
                        .get("commercialMessageConsent")
                        .asBoolean())
                .isTrue();
        // The consents of registration are untouched.
        assertThat(jdbc.sql("SELECT count(*) FROM shop.user_consents WHERE user_id = :id AND revoked_at IS NULL")
                        .param("id", session.userId())
                        .query(Integer.class)
                        .single())
                .isEqualTo(3);
    }

    @Test
    void withoutTokenIsUnauthenticated() {
        assertProblem(getAs(null, ME), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(patchAs(null, ME, "{\"firstName\":\"Zeynep\"}"), 401, "AUTH_UNAUTHENTICATED");
    }

    /** The access token outlives a ban or deletion by up to 15 minutes; the account endpoints check the status. */
    @Test
    void bannedAndDeletedAccountsAreTurnedAwayDespiteAValidToken() {
        Session banned = newSession();
        setStatus(banned.userId(), "BANNED");
        Session deleted = newSession();
        markDeleted(deleted.userId());

        assertProblem(getAs(banned.accessToken(), ME), 403, "AUTH_ACCOUNT_DISABLED");
        assertProblem(patchAs(banned.accessToken(), ME, "{\"firstName\":\"Zeynep\"}"), 403, "AUTH_ACCOUNT_DISABLED");
        assertProblem(getAs(deleted.accessToken(), ME), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(patchAs(deleted.accessToken(), ME, "{\"firstName\":\"Zeynep\"}"), 401, "AUTH_UNAUTHENTICATED");
        assertThat(jdbc.sql("SELECT first_name FROM shop.users WHERE id = :id")
                        .param("id", banned.userId())
                        .query(String.class)
                        .single())
                .isEqualTo("Ayşe");
    }

    private List<Map<String, Object>> consents(UUID userId) {
        return jdbc.sql("""
                        SELECT document_version, ip, revoked_at IS NOT NULL AS revoked FROM shop.user_consents
                        WHERE user_id = :id AND type = 'COMMERCIAL_MESSAGE' ORDER BY granted_at, revoked_at NULLS LAST
                        """).param("id", userId).query().listOfRows();
    }

    static void assertFieldError(MvcTestResult result, String field, String code) {
        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple(field, code));
    }
}
