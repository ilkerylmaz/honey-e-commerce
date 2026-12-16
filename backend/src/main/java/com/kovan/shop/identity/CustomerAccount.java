package com.kovan.shop.identity;

import java.util.UUID;

/**
 * Who places an order.
 *
 * @param firstName may be null, like the last name: not every account has a name
 */
public record CustomerAccount(UUID id, String firstName, String lastName, String email, boolean emailVerified) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "CustomerAccount[id=" + id + "]";
    }
}
