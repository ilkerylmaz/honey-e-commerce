package com.kovan.shop.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(OutputCaptureExtension.class)
class RequestLogFilterTest {

    private final RequestLogFilter filter = new RequestLogFilter();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    /** The thread serves other requests next: their lines must not carry the id of this one. */
    @Test
    void theIdEndsWithTheRequest() throws Exception {
        List<String> during = new ArrayList<>();

        filter.doFilter(request, response, (req, res) -> during.add(MDC.get("requestId")));

        assertThat(during).containsExactly(response.getHeader("X-Request-Id"));
        assertThat(MDC.get("requestId")).isNull();
    }

    /** No exception handler sees these; the server would log them after the id is gone. */
    @Test
    void anExceptionOfAnotherFilterIsLoggedAndAnswered(CapturedOutput output) throws Exception {
        FilterChain failing = (req, res) -> {
            throw new ServletException("filter failed");
        };

        filter.doFilter(request, response, failing);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(output.getAll()).contains("Unhandled exception", "filter failed", "GET /api/v1/products 500");
        assertThat(MDC.get("requestId")).isNull();
    }
}
