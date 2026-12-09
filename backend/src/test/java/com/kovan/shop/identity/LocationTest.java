package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Collator;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** GET /locations/cities and /locations/cities/{id}/districts — spec §6, acceptance criterion 33. */
class LocationTest extends AuthApiTest {

    private static final String CITIES = "/api/v1/locations/cities";

    /** Criterion 33: 81 provinces, Turkish alphabetical order, no token needed, cacheable. */
    @Test
    void citiesArePublicCachedAndInTurkishOrder() {
        MvcTestResult result = getAs(null, CITIES);

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("max-age=86400, public");
        List<JsonNode> cities = body(result).valueStream().toList();
        assertThat(cities).hasSize(81);
        assertThat(cities.getFirst().propertyNames()).containsExactlyInAnyOrder("id", "name");
        List<String> names = cities.stream().map(c -> c.get("name").asString()).toList();
        assertThat(names).isSortedAccordingTo(Collator.getInstance(Locale.forLanguageTag("tr")));
        assertThat(names.getFirst()).isEqualTo("Adana");
        assertThat(names.getLast()).isEqualTo("Zonguldak");
        // Turkish letters sort after their base letter: Ç after C, İ after I (Iğdır), Ş after S.
        assertThat(names.indexOf("Çanakkale")).isGreaterThan(names.indexOf("Bursa"));
        assertThat(names.indexOf("İstanbul")).isGreaterThan(names.indexOf("Iğdır"));
        assertThat(names.indexOf("Şanlıurfa")).isGreaterThan(names.indexOf("Sivas"));
        assertThat(cities).anySatisfy(c -> {
            assertThat(c.get("id").asInt()).isEqualTo(34);
            assertThat(c.get("name").asString()).isEqualTo("İstanbul");
        });
    }

    @Test
    void districtsBelongToTheirCity() {
        MvcTestResult result = getAs(null, CITIES + "/6/districts");

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("max-age=86400, public");
        List<Integer> ids =
                body(result).valueStream().map(d -> d.get("id").asInt()).toList();
        List<String> names =
                body(result).valueStream().map(d -> d.get("name").asString()).toList();
        assertThat(ids)
                .containsExactlyInAnyOrderElementsOf(jdbc.sql("SELECT id FROM shop.districts WHERE city_id = 6")
                        .query(Integer.class)
                        .list());
        assertThat(names).contains("Çankaya", "Keçiören").doesNotContain("Kadıköy");
        assertThat(names).isSortedAccordingTo(Collator.getInstance(Locale.forLanguageTag("tr")));
    }

    @Test
    void unknownCityIsNotFound() {
        assertProblem(getAs(null, CITIES + "/82/districts"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(getAs(null, CITIES + "/0/districts"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(getAs(null, CITIES + "/99999/districts"), 404, "RESOURCE_NOT_FOUND");
        assertProblem(getAs(null, CITIES + "/abc/districts"), 400, "VALIDATION_FAILED");
    }

    /** A logged-in user may call them too. */
    @Test
    void aTokenDoesNotHurt() {
        assertThat(getAs(newSession().accessToken(), CITIES)).hasStatusOk();
    }

    /** The Authorization header is ignored here: an expired or broken token cannot turn the public data into a 401. */
    @Test
    void anExpiredOrBrokenTokenIsIgnored() {
        String token = newSession().accessToken();
        clock.advance(java.time.Duration.ofMinutes(16));

        assertThat(getAs(token, CITIES)).hasStatusOk();
        assertThat(getAs(token, CITIES + "/6/districts")).hasStatusOk();
        assertThat(getAs("not.a.jwt", CITIES)).hasStatusOk();
        // Elsewhere the same token is rejected.
        assertProblem(getAs(token, ME), 401, "AUTH_UNAUTHENTICATED");
    }
}
