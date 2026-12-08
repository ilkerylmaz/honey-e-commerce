package com.kovan.shop.identity.application;

import java.time.Duration;

/**
 * The result of a login or refresh. {@code refreshToken} is the raw secret for the cookie; it exists only in this
 * response and is never logged or stored.
 */
public record IssuedTokens(String accessToken, Duration accessTokenTtl, String refreshToken, Duration refreshTokenTtl) {

    @Override
    public String toString() {
        return "IssuedTokens[accessTokenTtl=" + accessTokenTtl + ", refreshTokenTtl=" + refreshTokenTtl + "]";
    }
}
