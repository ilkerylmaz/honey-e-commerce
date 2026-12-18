package com.kovan.shop.audit.domain;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Which logs an admin wants to see (spec F5 §5.5). All conditions have to be met; a null one is none.
 *
 * @param from first day, in Istanbul
 * @param to last day, included
 */
public record AuditLogFilter(
        String entityType, UUID entityId, String action, UUID actorUserId, LocalDate from, LocalDate to) {}
