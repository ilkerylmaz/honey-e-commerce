package com.kovan.shop.common.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an id and logs one line about it (spec F6 §7). The id is on every log line the request causes,
 * asynchronous work included (AsyncConfig), and in the {@code X-Request-Id} header of the answer. It is always made
 * here: an id sent by the client is ignored, so nobody else decides what the logs say.
 *
 * <p>The line has the method, path, status and duration. Never add the query string (search texts), headers, body,
 * address or user. The outermost filter, so that the answers of the security filters have an id and a line too.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";

    /** The name in the log context; logging.pattern.correlation in application.yml prints it. */
    static final String LOG_KEY = "requestId";

    private static final String HEALTH_PATH = "/actuator/health";

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put(LOG_KEY, id);
        try {
            response.setHeader(HEADER, id);
            proceed(request, response, chain);
            if (!isHealth(request)) {
                log.info(
                        "{} {} {} {} ms",
                        request.getMethod(),
                        request.getRequestURI(),
                        response.getStatus(),
                        Duration.ofNanos(System.nanoTime() - start).toMillis());
            }
        } finally {
            MDC.remove(LOG_KEY);
        }
    }

    /**
     * ApiExceptionHandler answers what goes wrong in a controller. What still arrives here comes from a filter; the server
     * would log it after the id is gone.
     */
    private static void proceed(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException ex) {
            log.error("Unhandled exception", ex);
            if (!response.isCommitted()) {
                response.sendError(HttpStatus.INTERNAL_SERVER_ERROR.value());
            }
        }
    }

    /** Asked every few seconds by whatever watches the application. */
    private static boolean isHealth(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals(HEALTH_PATH) || path.startsWith(HEALTH_PATH + "/");
    }
}
