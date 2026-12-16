package com.kovan.shop.ordering.domain;

import com.kovan.shop.identity.CustomerAddress;

/**
 * An order's own copy of an address. Stored as JSON: the component names are the stored field names.
 *
 * @param postalCode may be null
 */
public record OrderAddress(
        String fullName, String phone, String cityName, String districtName, String addressLine, String postalCode) {

    public static OrderAddress of(CustomerAddress address) {
        return new OrderAddress(
                address.fullName(),
                address.phone(),
                address.cityName(),
                address.districtName(),
                address.addressLine(),
                address.postalCode());
    }

    /** No personal data in logs. */
    @Override
    public String toString() {
        return "OrderAddress[personal data omitted]";
    }
}
