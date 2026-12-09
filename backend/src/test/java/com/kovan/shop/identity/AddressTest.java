package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** /me/addresses — spec §6, §6.1 "Adresler", §6.2, acceptance criteria 24–26. */
class AddressTest extends AuthApiTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(5);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void createListUpdateAndDelete() {
        Session session = newSession();
        int kadikoy = districtId(34, "Kadıköy");

        MvcTestResult created = postAs(session.accessToken(), ADDRESSES, addressBody("  Ev  ", null));

        assertThat(created).hasStatus(201);
        JsonNode address = body(created);
        String id = address.get("id").asString();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(ADDRESSES + "/" + id);
        assertThat(address.propertyNames())
                .containsExactlyInAnyOrder(
                        "id",
                        "title",
                        "fullName",
                        "phone",
                        "districtId",
                        "districtName",
                        "cityId",
                        "cityName",
                        "addressLine",
                        "postalCode",
                        "isDefault");
        assertThat(address.get("title").asString()).isEqualTo("Ev");
        assertThat(address.get("districtName").asString()).isEqualTo("Çankaya");
        assertThat(address.get("cityId").asInt()).isEqualTo(6);
        assertThat(address.get("cityName").asString()).isEqualTo("Ankara");
        assertThat(address.get("postalCode").asString()).isEqualTo("06420");
        assertThat(address.get("isDefault").asBoolean()).isTrue();

        MvcTestResult listed = getAs(session.accessToken(), ADDRESSES);
        assertThat(listed).hasStatusOk();
        assertThat(ids(listed)).containsExactly(id);

        String changed = """
                {"title":"İş","fullName":"Zeynep Kaya","phone":"+905551112233","districtId":%d,
                 "addressLine":"Moda Caddesi No: 5 Kat: 3","postalCode":""}
                """.formatted(kadikoy);
        MvcTestResult updated = putAs(session.accessToken(), ADDRESSES + "/" + id, changed);
        assertThat(updated).hasStatusOk();
        assertThat(body(updated).get("title").asString()).isEqualTo("İş");
        assertThat(body(updated).get("cityName").asString()).isEqualTo("İstanbul");
        assertThat(body(updated).get("districtName").asString()).isEqualTo("Kadıköy");
        assertThat(body(updated).get("postalCode").isNull()).isTrue();
        assertThat(body(updated).get("isDefault").asBoolean()).isTrue();

        assertThat(deleteAs(session.accessToken(), ADDRESSES + "/" + id)).hasStatus(204);
        assertThat(ids(getAs(session.accessToken(), ADDRESSES))).isEmpty();
        assertProblem(deleteAs(session.accessToken(), ADDRESSES + "/" + id), 404, "RESOURCE_NOT_FOUND");
    }

    /** Criterion 24: another user's address is not found, and stays as it was. */
    @Test
    void anotherUsersAddressIsNotFound() {
        Session owner = newSession();
        Session intruder = newSession();
        String id = body(postAs(owner.accessToken(), ADDRESSES, addressBody("Ev", null)))
                .get("id")
                .asString();
        String before = jdbc.sql("SELECT row_to_json(a)::text FROM shop.addresses a WHERE id = :id")
                .param("id", UUID.fromString(id))
                .query(String.class)
                .single();

        assertThat(ids(getAs(intruder.accessToken(), ADDRESSES))).doesNotContain(id);
        assertProblem(
                putAs(intruder.accessToken(), ADDRESSES + "/" + id, addressBody("Benim", true)),
                404,
                "RESOURCE_NOT_FOUND");
        assertProblem(deleteAs(intruder.accessToken(), ADDRESSES + "/" + id), 404, "RESOURCE_NOT_FOUND");
        assertProblem(
                putAs(intruder.accessToken(), ADDRESSES + "/" + UUID.randomUUID(), addressBody("Yok", null)),
                404,
                "RESOURCE_NOT_FOUND");

        assertThat(jdbc.sql("SELECT row_to_json(a)::text FROM shop.addresses a WHERE id = :id")
                        .param("id", UUID.fromString(id))
                        .query(String.class)
                        .single())
                .isEqualTo(before);
        assertThat(ids(getAs(owner.accessToken(), ADDRESSES))).containsExactly(id);
    }

    /** Criterion 25. */
    @Test
    void eleventhAddressIsRefused() {
        Session session = newSession();
        for (int i = 1; i <= 10; i++) {
            assertThat(postAs(session.accessToken(), ADDRESSES, addressBody("Adres " + i, null)))
                    .hasStatus(201);
        }

        assertProblem(
                postAs(session.accessToken(), ADDRESSES, addressBody("Fazla", null)), 409, "ADDRESS_LIMIT_REACHED");
        assertThat(addressCount(session.userId())).isEqualTo(10);
    }

    /** Criterion 25 under concurrency: the user row lock keeps the limit. */
    @Test
    void concurrentAdditionsDoNotPassTheLimit() throws Exception {
        Session session = newSession();
        for (int i = 1; i <= 9; i++) {
            assertThat(postAs(session.accessToken(), ADDRESSES, addressBody("Adres " + i, null)))
                    .hasStatus(201);
        }
        String body = addressBody("Yarış", true);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return postAs(session.accessToken(), ADDRESSES, body)
                        .getResponse()
                        .getStatus();
            }));
        }
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get(30, TimeUnit.SECONDS));
        }
        assertThat(statuses).containsOnly(201, 409).containsOnlyOnce(201);
        assertThat(addressCount(session.userId())).isEqualTo(10);
        assertThat(defaultCount(session.userId())).isEqualTo(1);
    }

    /** Criterion 26 and the "always one default" rule. */
    @Test
    void thereIsAlwaysExactlyOneDefault() {
        Session session = newSession();
        String token = session.accessToken();

        String first = idOf(postAs(token, ADDRESSES, addressBody("Birinci", false)));
        assertThat(defaultId(token)).as("the first address becomes the default").isEqualTo(first);

        String second = idOf(postAs(token, ADDRESSES, addressBody("İkinci", true)));
        assertThat(defaultId(token)).isEqualTo(second);

        String third = idOf(postAs(token, ADDRESSES, addressBody("Üçüncü", null)));
        assertThat(defaultId(token)).isEqualTo(second);
        // Default first, then newest first.
        assertThat(ids(getAs(token, ADDRESSES))).containsExactly(second, third, first);

        // false on the default is ignored.
        MvcTestResult ignored = putAs(token, ADDRESSES + "/" + second, addressBody("İkinci", false));
        assertThat(ignored).hasStatusOk();
        assertThat(body(ignored).get("isDefault").asBoolean()).isTrue();
        assertThat(defaultId(token)).isEqualTo(second);

        // true moves it.
        assertThat(putAs(token, ADDRESSES + "/" + first, addressBody("Birinci", true)))
                .hasStatusOk();
        assertThat(defaultId(token)).isEqualTo(first);

        // Deleting the default makes the newest remaining address the default.
        assertThat(deleteAs(token, ADDRESSES + "/" + first)).hasStatus(204);
        assertThat(defaultId(token)).isEqualTo(third);
        assertThat(deleteAs(token, ADDRESSES + "/" + second)).hasStatus(204);
        assertThat(defaultId(token)).isEqualTo(third);
        assertThat(defaultCount(session.userId())).isEqualTo(1);
    }

    @Test
    void invalidAddressesAreRejected() {
        Session session = newSession();
        String token = session.accessToken();
        String valid = addressBody("Ev", null);

        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, addressBody("Ev", 9999, null)), "districtId", "DISTRICT_NOT_FOUND");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, addressBody("Ev", 40000, null)), "districtId", "DISTRICT_NOT_FOUND");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, valid.replace("+905321234567", "0532 123 45 67")), "phone", "Phone");
        ProfileTest.assertFieldError(postAs(token, ADDRESSES, valid.replace("+905321234567", "")), "phone", "NotBlank");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, valid.replace("Atatürk Bulvarı No: 1 Daire: 2", "Kısa")),
                "addressLine",
                "Size");
        ProfileTest.assertFieldError(postAs(token, ADDRESSES, valid.replace("06420", "6420")), "postalCode", "Pattern");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, valid.replace("\"Ev\"", "\"%s\"".formatted("x".repeat(31)))), "title", "Size");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, valid.replace("\"Ayşe Yılmaz\"", "\" \"")), "fullName", "NotBlank");
        ProfileTest.assertFieldError(
                postAs(token, ADDRESSES, valid.replaceAll("\"districtId\":\\d+", "\"districtId\":null")),
                "districtId",
                "NotNull");
        assertThat(addressCount(session.userId())).isZero();

        String id = idOf(postAs(token, ADDRESSES, valid));
        ProfileTest.assertFieldError(
                putAs(token, ADDRESSES + "/" + id, valid.replace("\"Ev\"", "\"%s\"".formatted("x".repeat(31)))),
                "title",
                "Size");
        ProfileTest.assertFieldError(
                putAs(token, ADDRESSES + "/" + id, addressBody("Ev", 9999, null)), "districtId", "DISTRICT_NOT_FOUND");
        assertProblem(putAs(token, ADDRESSES + "/not-a-uuid", valid), 400, "VALIDATION_FAILED");
    }

    /**
     * Control characters (NUL, which Postgres refuses, and line breaks) and invisible format characters (U+202E turns
     * the text around on a label) are rejected with a clean 400, never a 500.
     */
    @Test
    void controlAndFormatCharactersAreRejected() {
        Session session = newSession();
        String token = session.accessToken();
        String valid = addressBody("Ev", null);

        for (String bad : new String[] {"\\u0000", "\\u202E", "\\n", "\\u200B"}) {
            ProfileTest.assertFieldError(
                    postAs(token, ADDRESSES, valid.replace("\"Ev\"", "\"E" + bad + "v\"")),
                    "title",
                    "ADDRESS_INVALID_CHARACTERS");
            ProfileTest.assertFieldError(
                    postAs(token, ADDRESSES, valid.replace("\"Ayşe Yılmaz\"", "\"Ayşe" + bad + " Yılmaz\"")),
                    "fullName",
                    "ADDRESS_INVALID_CHARACTERS");
            ProfileTest.assertFieldError(
                    postAs(token, ADDRESSES, valid.replace("No: 1", "No: 1" + bad)),
                    "addressLine",
                    "ADDRESS_INVALID_CHARACTERS");
            ProfileTest.assertFieldError(
                    postAs(token, ADDRESSES, valid.replace("06420", "064" + bad + "2")), "postalCode", "Pattern");
            ProfileTest.assertFieldError(
                    postAs(token, ADDRESSES, valid.replace("+905321234567", "+90532123456" + bad)), "phone", "Phone");
        }
        assertThat(addressCount(session.userId())).isZero();
        // Turkish letters and the usual punctuation are fine.
        assertThat(postAs(token, ADDRESSES, valid.replace("No: 1", "No: 1/A (Çğıöşü), İç Kapı #3")))
                .hasStatus(201);
    }

    @Test
    void withoutTokenIsUnauthenticated() {
        assertProblem(getAs(null, ADDRESSES), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(postAs(null, ADDRESSES, addressBody("Ev", null)), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(
                putAs(null, ADDRESSES + "/" + UUID.randomUUID(), addressBody("Ev", null)), 401, "AUTH_UNAUTHENTICATED");
        assertProblem(deleteAs(null, ADDRESSES + "/" + UUID.randomUUID()), 401, "AUTH_UNAUTHENTICATED");
    }

    @Test
    void bannedAccountIsTurnedAway() {
        Session session = newSession();
        setStatus(session.userId(), "BANNED");

        assertProblem(getAs(session.accessToken(), ADDRESSES), 403, "AUTH_ACCOUNT_DISABLED");
        assertProblem(postAs(session.accessToken(), ADDRESSES, addressBody("Ev", null)), 403, "AUTH_ACCOUNT_DISABLED");
        assertThat(addressCount(session.userId())).isZero();
    }

    private String idOf(MvcTestResult created) {
        assertThat(created).hasStatus(201);
        return body(created).get("id").asString();
    }

    private List<String> ids(MvcTestResult list) {
        assertThat(list).hasStatusOk();
        return body(list).valueStream().map(a -> a.get("id").asString()).toList();
    }

    private String defaultId(String token) {
        List<String> defaults = body(getAs(token, ADDRESSES))
                .valueStream()
                .filter(a -> a.get("isDefault").asBoolean())
                .map(a -> a.get("id").asString())
                .toList();
        assertThat(defaults).hasSize(1);
        return defaults.getFirst();
    }

    private int addressCount(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM shop.addresses WHERE user_id = :id")
                .param("id", userId)
                .query(Integer.class)
                .single();
    }

    private int defaultCount(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM shop.addresses WHERE user_id = :id AND is_default")
                .param("id", userId)
                .query(Integer.class)
                .single();
    }
}
