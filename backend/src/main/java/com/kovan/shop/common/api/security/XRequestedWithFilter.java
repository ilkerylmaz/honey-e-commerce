package com.kovan.shop.common.api.security;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * CSRF defence of the cookie-authenticated auth endpoints (spec §5, PLAN §7.4): every POST under
 * {@code /api/v1/auth/**} must carry {@code X-Requested-With: XMLHttpRequest}. A cross-site form cannot set the header,
 * and a cross-site script that sets it triggers a CORS preflight that only allowed origins pass. Complements the
 * SameSite=Strict refresh cookie.
 *
 * <p>Not a bean on purpose: Spring Boot would also register it as a servlet filter for every request.
 */
class XRequestedWithFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Requested-With";
    static final String VALUE = "XMLHttpRequest";

    private final SecurityProblemResponder responder;

    XRequestedWithFilter(SecurityProblemResponder responder) {
        this.responder = responder;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (requiresHeader(request) && !VALUE.equalsIgnoreCase(request.getHeader(HEADER))) {
            responder.respond(
                    request, response, new DomainException(ErrorCodes.AUTH_CSRF_CHECK_FAILED, HttpStatus.FORBIDDEN));
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean requiresHeader(HttpServletRequest request) {
        return SecurityPaths.AUTH_POST.matches(request);
    }
}
