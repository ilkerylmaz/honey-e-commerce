package com.kovan.shop.identity.api;

import com.kovan.shop.common.api.security.SecurityConfig;
import java.time.Duration;
import org.springframework.http.ResponseCookie;

/** The refresh token cookie of ADR-0003 / spec §5. Only sent to the auth endpoints. */
final class RefreshTokenCookie {

    static final String NAME = "refresh_token";

    private RefreshTokenCookie() {}

    static String issue(String refreshToken, Duration maxAge) {
        return base(refreshToken).maxAge(maxAge).build().toString();
    }

    /** Same attributes, so the browser replaces the cookie, and Max-Age=0, so it deletes it. */
    static String clear() {
        return base("").maxAge(Duration.ZERO).build().toString();
    }

    private static ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(SecurityConfig.AUTH_PATH);
    }
}
