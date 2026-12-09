package com.kovan.shop.identity.api;

import com.kovan.shop.identity.application.ClientInfo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/** Where a request came from: the direct peer address for now (spec §6.3). */
final class Clients {

    private Clients() {}

    static ClientInfo of(HttpServletRequest request) {
        return new ClientInfo(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }
}
