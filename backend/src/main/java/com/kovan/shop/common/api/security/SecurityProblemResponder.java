package com.kovan.shop.common.api.security;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Renders the errors of the security filter chain. They are handed to Spring MVC's exception resolvers as a
 * {@link DomainException}, so ApiExceptionHandler writes them: the body has exactly the shape of every other error.
 *
 * <p>Only {@code /api/**} answers 401/403. Any other denied path answers 404 RESOURCE_NOT_FOUND, as if it did not exist:
 * e.g. unexposed actuator endpoints or the API documentation when it is disabled.
 */
@Component
public class SecurityProblemResponder implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final HandlerExceptionResolver resolver;

    SecurityProblemResponder(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    /** No or invalid access token. */
    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) {
        respond(
                request,
                response,
                isApi(request)
                        ? new DomainException(ErrorCodes.AUTH_UNAUTHENTICATED, HttpStatus.UNAUTHORIZED)
                        : notFound());
    }

    /** Authenticated but not allowed. */
    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException) {
        respond(
                request,
                response,
                isApi(request) ? new DomainException(ErrorCodes.AUTH_ACCESS_DENIED, HttpStatus.FORBIDDEN) : notFound());
    }

    void respond(HttpServletRequest request, HttpServletResponse response, DomainException problem) {
        resolver.resolveException(request, response, null, problem);
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    private static boolean isApi(HttpServletRequest request) {
        return SecurityPaths.API.matches(request);
    }
}
