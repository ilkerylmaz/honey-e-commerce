package com.kovan.shop.payment.domain;

import java.util.Set;

/**
 * Where an attempt to pay stands (spec F4 §5.3). Only goes forward. Nothing is charged before AUTHORIZING, so giving an
 * attempt up is safe until then.
 */
public enum PaymentStatus {
    /** The provider has not answered yet. */
    INITIATED,
    /** The customer is at the bank's 3D Secure page. */
    THREEDS_PENDING,
    /** The provider is being told to charge the card, or was told and the result is open. */
    AUTHORIZING,
    SUCCEEDED,
    FAILED;

    /** Attempts a newer one replaces. */
    public static final Set<PaymentStatus> REPLACEABLE = Set.of(INITIATED, THREEDS_PENDING);

    public boolean canTransitionTo(PaymentStatus next) {
        return switch (this) {
            case INITIATED -> next == THREEDS_PENDING || next == FAILED;
            case THREEDS_PENDING -> next == AUTHORIZING || next == FAILED;
            case AUTHORIZING -> next == SUCCEEDED || next == FAILED;
            case SUCCEEDED, FAILED -> false;
        };
    }
}
