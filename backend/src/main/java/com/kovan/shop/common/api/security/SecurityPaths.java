package com.kovan.shop.common.api.security;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import java.util.stream.Stream;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Request matchers shared by the authorization rules, the X-Requested-With filter, the bearer token resolver and the
 * error responder. They match the parsed, decoded path the way Spring MVC routes it, so an encoded path such as
 * {@code /api/v1/%61uth/refresh} cannot slip past one check while reaching the controller.
 */
final class SecurityPaths {

    /** Cookie-authenticated endpoints live here; the refresh cookie's Path. */
    static final String AUTH = "/api/v1/auth";

    static final RequestMatcher API = pathPattern("/api/**");
    static final RequestMatcher API_V1 = pathPattern("/api/v1/**");
    static final RequestMatcher ADMIN = pathPattern("/api/v1/admin/**");
    static final RequestMatcher AUTH_POST = pathPattern(HttpMethod.POST, AUTH + "/**");

    /** Public auth endpoints. They also ignore any Authorization header, so a stale access token cannot block them. */
    static final RequestMatcher PUBLIC_AUTH = new OrRequestMatcher(
            Stream.of("register", "verify-email", "forgot-password", "reset-password", "login", "refresh", "logout")
                    .map(name -> (RequestMatcher) pathPattern(HttpMethod.POST, AUTH + "/" + name))
                    .toList());

    /** Only these exact paths: a deeper one, such as {@code /actuator/health/readiness/db}, names a component. */
    static final RequestMatcher HEALTH = new OrRequestMatcher(
            pathPattern(HttpMethod.GET, "/actuator/health"),
            pathPattern(HttpMethod.GET, "/actuator/health/liveness"),
            pathPattern(HttpMethod.GET, "/actuator/health/readiness"));

    /** Public too, and like PUBLIC_AUTH it ignores any Authorization header. */
    static final RequestMatcher LOCATIONS = pathPattern(HttpMethod.GET, "/api/v1/locations/**");

    /**
     * The public catalog (spec F2 §5): reading only, and only these exact paths; a deeper path such as
     * {@code /api/v1/products/a/b} is not public. Writing to these paths stays authenticated, and the admin catalog lives
     * under /api/v1/admin. Like LOCATIONS it ignores any Authorization header.
     */
    static final RequestMatcher PUBLIC_CATALOG = new OrRequestMatcher(
            pathPattern(HttpMethod.GET, "/api/v1/categories"),
            pathPattern(HttpMethod.GET, "/api/v1/products"),
            pathPattern(HttpMethod.GET, "/api/v1/products/filters"),
            pathPattern(HttpMethod.GET, "/api/v1/products/{slug}"));

    /**
     * Calculates a guest's cart without storing anything (spec F3 §5). The only public cart endpoint; like LOCATIONS it
     * ignores any Authorization header.
     */
    static final RequestMatcher CART_PREVIEW = pathPattern(HttpMethod.POST, "/api/v1/cart/preview");

    /** The shipping fee and threshold the storefront names (spec F5 §5.7). Like LOCATIONS it ignores any Authorization header. */
    static final RequestMatcher SHIPPING = pathPattern(HttpMethod.GET, "/api/v1/shipping");

    /**
     * Product images of the local storage adapter (spec F2 §13), read only. Like LOCATIONS it ignores any Authorization
     * header. With the Supabase adapter nothing is served here and the path answers 404.
     */
    static final RequestMatcher MEDIA = pathPattern(HttpMethod.GET, "/media/**");

    /**
     * Where a bank's page sends the customer's browser back to (spec F4 §5.4, §8.2). Public: the callback proves itself by
     * its signature. Like LOCATIONS it ignores any Authorization header.
     */
    static final String PAYMENT_CALLBACK_PATH = "/api/v1/payments/iyzico/callback";

    /** The simulated bank (spec F4 §8.1). Unless payments are simulated, nothing is served here and it answers 404. */
    static final String MOCK_BANK_PATH = "/api/v1/payments/mock/3ds";

    static final RequestMatcher PAYMENT_PAGES = new OrRequestMatcher(
            pathPattern(HttpMethod.POST, PAYMENT_CALLBACK_PATH),
            pathPattern(HttpMethod.GET, MOCK_BANK_PATH),
            pathPattern(HttpMethod.POST, MOCK_BANK_PATH));

    static final RequestMatcher API_DOCS = new OrRequestMatcher(
            pathPattern(HttpMethod.GET, "/v3/api-docs"),
            pathPattern(HttpMethod.GET, "/v3/api-docs/**"),
            pathPattern(HttpMethod.GET, "/swagger-ui/**"),
            pathPattern(HttpMethod.GET, "/swagger-ui.html"));

    /** Answers that are pages with scripts of their own, not data (spec F6 §6.2). */
    static final RequestMatcher SCRIPTED_PAGES = new OrRequestMatcher(API_DOCS, pathPattern(MOCK_BANK_PATH));

    private SecurityPaths() {}
}
