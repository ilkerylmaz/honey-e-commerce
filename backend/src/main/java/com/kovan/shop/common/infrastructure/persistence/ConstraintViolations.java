package com.kovan.shop.common.infrastructure.persistence;

import org.hibernate.exception.ConstraintViolationException;

/** Recognises which database constraint a failed write violated, e.g. a unique key lost to a concurrent request. */
public final class ConstraintViolations {

    private ConstraintViolations() {}

    /**
     * Whether {@code ex} or one of its causes is a violation of {@code constraint}. Hibernate reports the name without
     * the schema; one is stripped if a driver adds it. Case is ignored.
     */
    public static boolean violates(Throwable ex, String constraint) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                String name = violation.getConstraintName();
                return name.substring(name.lastIndexOf('.') + 1).equalsIgnoreCase(constraint);
            }
        }
        return false;
    }
}
