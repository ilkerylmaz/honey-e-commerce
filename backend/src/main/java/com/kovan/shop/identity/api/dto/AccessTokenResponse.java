package com.kovan.shop.identity.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The refresh token is not here: it travels in the httpOnly {@code refresh_token} cookie. */
public record AccessTokenResponse(
        @Schema(description = "RS256 JWT; send as Authorization: Bearer. Keep it in memory only.")
        String accessToken,

        @Schema(description = "Seconds until the access token expires")
        long expiresIn) {

    @Override
    public String toString() {
        return "AccessTokenResponse[expiresIn=" + expiresIn + "]";
    }
}
