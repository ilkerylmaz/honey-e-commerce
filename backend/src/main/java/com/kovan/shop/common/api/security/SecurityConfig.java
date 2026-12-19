package com.kovan.shop.common.api.security;

import com.kovan.shop.common.api.RequestLogFilter;
import com.kovan.shop.common.domain.AccessTokenClaims;
import com.kovan.shop.common.domain.Permissions;
import jakarta.servlet.DispatcherType;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.writers.CompositeHeaderWriter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless API security (ADR-0003, spec §5, PLAN §7.4). Access tokens are RS256 JWTs (see JwtConfig); their {@code
 * perms} claim becomes the authorities verbatim, so {@code hasAuthority('catalog:write')} works, and {@code roles}
 * additionally become {@code ROLE_*}. Anything not listed below is denied.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    /** Cookie-authenticated endpoints live here; the refresh cookie's Path. */
    public static final String AUTH_PATH = SecurityPaths.AUTH;

    /** The API answers with data: should a browser ever show it as a page, it loads, runs and frames nothing. */
    private static final String DATA_CSP = "default-src 'none'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityProblemResponder problems,
            @Value("${springdoc.api-docs.enabled:true}") boolean apiDocsEnabled)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> {})
                // In addition to the defaults (nosniff, X-Frame-Options: DENY, no-store).
                .headers(headers -> headers.addHeaderWriter(dataHeaders()))
                .authorizeHttpRequests(authorize -> {
                    // Error dispatches render an error that has already been decided.
                    authorize.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    authorize.requestMatchers(SecurityPaths.HEALTH).permitAll();
                    authorize.requestMatchers(SecurityPaths.PUBLIC_AUTH).permitAll();
                    authorize.requestMatchers(SecurityPaths.LOCATIONS).permitAll();
                    authorize.requestMatchers(SecurityPaths.PUBLIC_CATALOG).permitAll();
                    authorize.requestMatchers(SecurityPaths.CART_PREVIEW).permitAll();
                    authorize.requestMatchers(SecurityPaths.SHIPPING).permitAll();
                    authorize.requestMatchers(SecurityPaths.PAYMENT_PAGES).permitAll();
                    authorize.requestMatchers(SecurityPaths.MEDIA).permitAll();
                    if (apiDocsEnabled) {
                        authorize.requestMatchers(SecurityPaths.API_DOCS).permitAll();
                    }
                    // Defence in depth: every admin endpoint also checks its own permission with @PreAuthorize
                    // (enforced by ArchitectureRules); this keeps out tokens without any admin permission.
                    authorize
                            .requestMatchers(SecurityPaths.ADMIN)
                            .hasAnyAuthority(Permissions.ALL.toArray(String[]::new));
                    authorize.requestMatchers(SecurityPaths.API_V1).authenticated();
                    authorize.anyRequest().denyAll();
                })
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(bearerTokenResolver())
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .addFilterBefore(new XRequestedWithFilter(problems), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** Set only where missing: the files under /media have a stricter policy. */
    private static HeaderWriter dataHeaders() {
        return new DelegatingRequestMatcherHeaderWriter(
                new NegatedRequestMatcher(SecurityPaths.SCRIPTED_PAGES),
                new CompositeHeaderWriter(List.of(
                        new ContentSecurityPolicyHeaderWriter(DATA_CSP),
                        new ReferrerPolicyHeaderWriter(ReferrerPolicy.NO_REFERRER))));
    }

    /**
     * {@code /api/v1/**} may be called from the configured frontend origins. Only the auth endpoints, which use the
     * refresh cookie, allow credentials. Actuator keeps its own CORS settings (management.endpoints.web.cors).
     *
     * <p>The payment pages are not called by scripts: a browser posts a form to them, coming from a page of the bank, and
     * sends that page's origin along. Any origin has to get through there (spec F4 §8.2), without credentials.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:}") List<String> allowedOrigins) {
        List<String> origins = allowedOrigins.stream()
                .map(String::strip)
                .filter(o -> !o.isEmpty())
                .toList();
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // The first matching pattern wins, so the narrower ones are registered first.
        source.registerCorsConfiguration(SecurityPaths.PAYMENT_CALLBACK_PATH, formPosts());
        source.registerCorsConfiguration(SecurityPaths.MOCK_BANK_PATH, formPosts());
        source.registerCorsConfiguration(SecurityPaths.AUTH + "/**", cors(origins, true));
        source.registerCorsConfiguration("/api/v1/**", cors(origins, false));
        return source;
    }

    private static CorsConfiguration formPosts() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(CorsConfiguration.ALL));
        config.setAllowedMethods(List.of("GET", "POST"));
        config.setAllowCredentials(false);
        return config;
    }

    private static CorsConfiguration cors(List<String> origins, boolean allowCredentials) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of(
                HttpHeaders.AUTHORIZATION,
                HttpHeaders.CONTENT_TYPE,
                HttpHeaders.ACCEPT,
                HttpHeaders.ACCEPT_LANGUAGE,
                XRequestedWithFilter.HEADER,
                "Idempotency-Key"));
        config.setExposedHeaders(List.of(HttpHeaders.LOCATION, HttpHeaders.RETRY_AFTER, RequestLogFilter.HEADER));
        config.setAllowCredentials(allowCredentials);
        config.setMaxAge(Duration.ofHours(1));
        return config;
    }

    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver standard = new DefaultBearerTokenResolver();
        // Public endpoints ignore the Authorization header, so an expired or broken token cannot turn them into a 401.
        return request -> SecurityPaths.PUBLIC_AUTH.matches(request)
                        || SecurityPaths.LOCATIONS.matches(request)
                        || SecurityPaths.PUBLIC_CATALOG.matches(request)
                        || SecurityPaths.CART_PREVIEW.matches(request)
                        || SecurityPaths.SHIPPING.matches(request)
                        || SecurityPaths.PAYMENT_PAGES.matches(request)
                        || SecurityPaths.MEDIA.matches(request)
                ? null
                : standard.resolve(request);
    }

    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::authorities);
        return converter;
    }

    static Collection<GrantedAuthority> authorities(Jwt jwt) {
        Stream<GrantedAuthority> permissions =
                claimValues(jwt, AccessTokenClaims.PERMISSIONS).map(SimpleGrantedAuthority::new);
        Stream<GrantedAuthority> roles =
                claimValues(jwt, AccessTokenClaims.ROLES).map(role -> new SimpleGrantedAuthority("ROLE_" + role));
        return Stream.concat(permissions, roles).toList();
    }

    private static Stream<String> claimValues(Jwt jwt, String claim) {
        List<String> values = jwt.getClaimAsStringList(claim);
        return values == null ? Stream.empty() : values.stream();
    }
}
