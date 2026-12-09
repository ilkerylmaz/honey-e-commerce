package com.kovan.shop.identity.application;

import com.kovan.shop.identity.domain.Address;
import com.kovan.shop.identity.domain.District;
import java.util.UUID;

/** An address with its district and province names (spec §6 "Adres"). */
public record AddressView(
        UUID id,
        String title,
        String fullName,
        String phone,
        int districtId,
        String districtName,
        int cityId,
        String cityName,
        String addressLine,
        String postalCode,
        boolean isDefault) {

    static AddressView of(Address address) {
        District district = address.getDistrict();
        return new AddressView(
                address.getId(),
                address.getTitle(),
                address.getFullName(),
                address.getPhone(),
                district.getId(),
                district.getName(),
                district.getCity().getId(),
                district.getCity().getName(),
                address.getAddressLine(),
                address.getPostalCode(),
                address.isDefault());
    }

    @Override
    public String toString() {
        return "AddressView[id=" + id + "]";
    }
}
