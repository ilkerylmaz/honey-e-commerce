package com.kovan.shop.identity;

import java.util.UUID;

/**
 * A saved address with everything an order copies.
 *
 * @param postalCode may be null
 */
public record CustomerAddress(
        UUID id,
        String fullName,
        String phone,
        String cityName,
        String districtName,
        String addressLine,
        String postalCode) {

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "CustomerAddress[id=" + id + "]";
    }
}
