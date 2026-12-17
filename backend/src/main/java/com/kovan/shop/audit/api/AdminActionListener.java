package com.kovan.shop.audit.api;

import com.kovan.shop.audit.application.AuditTrail;
import com.kovan.shop.common.api.ClientAddress;
import com.kovan.shop.common.domain.AdminAction;
import java.net.InetAddress;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Takes in the admin actions of every module, on the publisher's thread and in its transaction. Knows none of the
 * modules, only {@link AdminAction}.
 */
@Component
class AdminActionListener {

    private final AuditTrail trail;

    AdminActionListener(AuditTrail trail) {
        this.trail = trail;
    }

    @EventListener
    void on(AdminAction action) {
        trail.record(action, clientAddress());
    }

    /** Null outside a request. */
    private static InetAddress clientAddress() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? ClientAddress.of(attributes.getRequest())
                : null;
    }
}
