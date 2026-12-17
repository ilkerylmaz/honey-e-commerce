package com.kovan.shop.audit.application;

import com.kovan.shop.audit.infrastructure.AuditLogRepository;
import com.kovan.shop.common.domain.AdminAction;
import java.net.InetAddress;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores what admins changed (spec F5 §5.5). Needs the transaction of the change: a failure here undoes the change too,
 * and a change that is undone leaves no log.
 */
@Service
public class AuditTrail {

    private static final int MAX_LABEL = 200;

    private final AuditLogRepository logs;
    private final Clock clock;

    AuditTrail(AuditLogRepository logs, Clock clock) {
        this.logs = logs;
        this.clock = clock;
    }

    /**
     * Does nothing if the action changed nothing.
     *
     * @param ip of the admin; null if unknown
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AdminAction action, InetAddress ip) {
        Map<String, Object> before = changed(action.before(), action.after());
        Map<String, Object> after = changed(action.after(), action.before());
        if (before.isEmpty() && after.isEmpty()) {
            return;
        }
        logs.insert(
                action.actorUserId(),
                action.action().name(),
                action.entityType().name(),
                action.entityId(),
                cut(action.entityLabel()),
                before,
                after,
                ip,
                clock.instant());
    }

    /** The fields of {@code state} that {@code other} has not or has with another value. */
    private static Map<String, Object> changed(Map<String, Object> state, Map<String, Object> other) {
        Map<String, Object> changed = new TreeMap<>(state);
        changed.entrySet().removeIf(field -> Objects.equals(field.getValue(), other.get(field.getKey())));
        return changed;
    }

    /** By code points, so that no character is cut in half. */
    private static String cut(String label) {
        return label == null || label.codePointCount(0, label.length()) <= MAX_LABEL
                ? label
                : label.substring(0, label.offsetByCodePoints(0, MAX_LABEL));
    }
}
