package com.kovan.shop.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.kovan.shop.common.domain.DomainException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/*
 * Tests the MVC error rendering only. The slice would apply Spring Boot's default security instead of SecurityConfig, so
 * the servlet filters are left out; the security responses are covered by the integration tests.
 */
@WebMvcTest(controllers = ApiExceptionHandlerTest.ProbeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ApiExceptionHandlerTest.ProbeController.class)
@ActiveProfiles("test")
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void invalidBodyListsFieldErrors() {
        MvcTestResult result = postJson("{\"email\":\"not-an-email\",\"name\":\"\"}");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(tuple("email", "Email"), tuple("name", "NotBlank"));
    }

    /** A constraint whose message template is an UPPER_SNAKE_CASE word reports that word as the code. */
    @Test
    void constraintMayReportItsOwnCode() {
        MvcTestResult result = postJson("{\"name\":\"x\",\"nickname\":\"abcd\",\"motto\":\"abcd\"}");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactlyInAnyOrder(tuple("nickname", "NICKNAME_TOO_LONG"), tuple("motto", "Size"));
    }

    @Test
    void invalidRequestParameterListsFieldErrors() {
        MvcTestResult result = mvc.get().uri("/probe?size=0").exchange();

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors")
                .asArray()
                .extracting("field", "code")
                .containsExactly(tuple("size", "Min"));
    }

    @Test
    void unreadableBodyIsBadRequest() {
        MvcTestResult result = postJson("{not json");

        assertProblem(result, 400, "VALIDATION_FAILED");
        assertThat(result).bodyJson().doesNotHavePath("$.errors").doesNotHavePath("$.detail");
    }

    @Test
    void parameterTypeMismatchIsBadRequest() {
        assertProblem(mvc.get().uri("/probe?size=abc").exchange(), 400, "VALIDATION_FAILED");
    }

    @Test
    void unknownPathIsNotFound() {
        MvcTestResult result = mvc.get().uri("/api/v1/nothing-here").exchange();

        assertProblem(result, 404, "RESOURCE_NOT_FOUND");
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.instance", path -> assertThat(path).isEqualTo("/api/v1/nothing-here"))
                .doesNotHavePath("$.detail");
    }

    @Test
    void wrongMethodKeepsStatusAndAllowHeader() {
        MvcTestResult result = mvc.delete().uri("/probe").exchange();

        assertProblem(result, 405, "REQUEST_NOT_SUPPORTED");
        assertThat(result).headers().containsHeader(HttpHeaders.ALLOW);
    }

    @Test
    void unsupportedMediaTypeIsNotAServerError() {
        MvcTestResult result = mvc.post()
                .uri("/probe")
                .contentType(MediaType.TEXT_PLAIN)
                .content("hello")
                .exchange();

        assertProblem(result, 415, "REQUEST_NOT_SUPPORTED");
    }

    @Test
    void domainExceptionUsesItsStatusAndCode() {
        MvcTestResult result = mvc.get().uri("/probe/conflict").exchange();

        assertProblem(result, 409, "CART_ITEM_OUT_OF_STOCK");
        assertThat(result).bodyJson().doesNotHavePath("$.errors");
    }

    @Test
    void optimisticLockingFailureIsConcurrentModification() {
        assertProblem(mvc.get().uri("/probe/stale").exchange(), 409, "CONCURRENT_MODIFICATION");
    }

    @Test
    void tooLargeUploadIsImageTooLarge() {
        assertProblem(mvc.get().uri("/probe/too-large").exchange(), 413, "IMAGE_TOO_LARGE");
    }

    @Test
    void unexpectedExceptionLeaksNothing() {
        MvcTestResult result = mvc.get().uri("/probe/boom").exchange();

        assertProblem(result, 500, "INTERNAL_ERROR");
        assertThat(result).bodyText().doesNotContain("secret-internal-detail").doesNotContain("IllegalStateException");
    }

    private MvcTestResult postJson(String body) {
        return mvc.post()
                .uri("/probe")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static void assertProblem(MvcTestResult result, int status, String expectedCode) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result)
                .bodyJson()
                .hasPathSatisfying("$.type", type -> assertThat(type).isEqualTo("about:blank"))
                .hasPathSatisfying("$.status", value -> assertThat(value).isEqualTo(status))
                .hasPathSatisfying("$.code", code -> assertThat(code).isEqualTo(expectedCode))
                .hasPath("$.title")
                .hasPath("$.instance");
    }

    record ProbeRequest(
            @Email String email,
            @NotBlank String name,
            @Size(max = 3, message = "NICKNAME_TOO_LONG") String nickname,
            @Size(max = 3, message = "too long") String motto) {}

    @RestController
    static class ProbeController {

        @PostMapping(path = "/probe", consumes = MediaType.APPLICATION_JSON_VALUE)
        void create(@Valid @RequestBody ProbeRequest request) {}

        @GetMapping("/probe")
        void list(@RequestParam @Min(1) int size) {}

        @GetMapping("/probe/conflict")
        void conflict() {
            throw new DomainException("CART_ITEM_OUT_OF_STOCK", HttpStatus.CONFLICT);
        }

        @GetMapping("/probe/stale")
        void stale() {
            throw new ObjectOptimisticLockingFailureException("Product", "secret-id");
        }

        @GetMapping("/probe/too-large")
        void tooLarge() {
            throw new MaxUploadSizeExceededException(5 * 1024 * 1024);
        }

        @GetMapping("/probe/boom")
        void boom() {
            throw new IllegalStateException("secret-internal-detail");
        }
    }
}
