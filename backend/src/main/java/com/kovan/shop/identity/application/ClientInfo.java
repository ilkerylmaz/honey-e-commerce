package com.kovan.shop.identity.application;

/**
 * Where a request came from, recorded with consents and refresh tokens. The IP is the direct peer for now; trusting
 * X-Forwarded-For waits for the deploy decision (spec §6.3).
 */
public record ClientInfo(String ip, String userAgent) {

    private static final int MAX_USER_AGENT = 512;

    public ClientInfo {
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }
    }
}
