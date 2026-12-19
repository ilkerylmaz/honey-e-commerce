package com.kovan.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.kovan.shop.TestProbeController;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The id and the log line of every request (spec F6 §7, criteria 15 and 16). Here for the mails of a registration. */
@ExtendWith(OutputCaptureExtension.class)
class RequestIdTest extends AuthApiTest {

    private static final String HEADER = "X-Request-Id";

    /** Whoever answers: a controller, the exception handler or a security filter. */
    @ParameterizedTest
    @CsvSource({
        "/api/v1/categories, 200",
        "/api/v1/products/there-is-none, 404",
        TestProbeController.AUTHENTICATED + ", 401",
        "/not-a-path, 404"
    })
    void everyRequestHasOneLineWithItsId(String path, int status, CapturedOutput output) {
        MvcTestResult result = mvc.get().uri(path).exchange();

        assertThat(result).hasStatus(status);
        assertThat(linesWith(requestId(result), output))
                .singleElement()
                .asString()
                .containsPattern("GET " + path + " " + status + " \\d+ ms");
    }

    @Test
    void refusedRequestsHaveAnIdToo(CapturedOutput output) {
        MvcTestResult otherOrigin = mvc.get()
                .uri("/api/v1/categories")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .exchange();
        MvcTestResult noCsrfHeader = mvc.post().uri(AUTH + "/refresh").exchange();

        for (MvcTestResult refused : List.of(otherOrigin, noCsrfHeader)) {
            assertThat(refused).hasStatus(403);
            assertThat(linesWith(requestId(refused), output)).singleElement();
        }
    }

    @Test
    void theIdLeadsToTheUnexpectedError(CapturedOutput output) {
        MvcTestResult failed =
                mvc.get().uri(TestProbeController.FAILING).with(user("someone")).exchange();

        assertThat(failed).hasStatus(500);
        assertThat(linesWith(requestId(failed), output))
                .anyMatch(line -> line.contains("Unhandled exception"))
                .anyMatch(line -> line.contains("GET " + TestProbeController.FAILING + " 500"));
    }

    @Test
    void theMailOfARequestLogsWithItsId(CapturedOutput output) {
        MvcTestResult registration = register(uniqueEmail(), PASSWORD);
        asyncTasks.awaitIdle();

        assertThat(registration).hasStatus(202);
        assertThat(linesWith(requestId(registration), output))
                .anyMatch(line -> line.contains("Mail EMAIL_VERIFICATION sent"))
                .anyMatch(line -> line.contains("POST " + AUTH + "/register 202"));
    }

    @Test
    void theClientDoesNotChooseTheId(CapturedOutput output) {
        String sent = UUID.randomUUID().toString();

        MvcTestResult result =
                mvc.get().uri("/api/v1/categories").header(HEADER, sent).exchange();

        assertThat(requestId(result)).isNotEqualTo(sent);
        assertThat(output.getAll()).doesNotContain(sent);
    }

    @Test
    void scriptsOfTheShopMayReadTheId() {
        assertThat(mvc.get()
                        .uri("/api/v1/categories")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .exchange()
                        .getResponse()
                        .getHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS))
                .contains(HEADER);
    }

    @Test
    void theLineLeavesOutWhatTheClientSent(CapturedOutput output) {
        MvcTestResult search = mvc.get()
                .uri("/api/v1/products?q=gizli-arama")
                .header(HttpHeaders.AUTHORIZATION, "Bearer gizli-token")
                .header(HttpHeaders.USER_AGENT, "gizli-tarayici")
                .exchange();

        assertThat(search).hasStatusOk();
        assertThat(linesWith(requestId(search), output))
                .singleElement()
                .asString()
                .contains("GET /api/v1/products 200")
                .doesNotContain("gizli")
                .doesNotContain("127.0.0.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"})
    void healthRequestsAreNotLogged(String path, CapturedOutput output) {
        assertThat(linesWith(requestId(mvc.get().uri(path).exchange()), output)).isEmpty();
    }

    private static String requestId(MvcTestResult result) {
        String id = result.getResponse().getHeader(HEADER);
        assertThat(id).as(HEADER).isNotNull();
        assertThat(UUID.fromString(id)).hasToString(id);
        return id;
    }

    private static List<String> linesWith(String id, CapturedOutput output) {
        return output.getAll().lines().filter(line -> line.contains(id)).toList();
    }
}
