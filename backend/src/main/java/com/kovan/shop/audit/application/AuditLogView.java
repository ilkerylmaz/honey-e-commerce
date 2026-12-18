package com.kovan.shop.audit.application;

import com.kovan.shop.audit.domain.AuditLog;

/** @param actorEmail of the admin's account as it is now; null if it was deleted */
public record AuditLogView(AuditLog log, String actorEmail) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "AuditLogView[" + log + "]";
    }
}
